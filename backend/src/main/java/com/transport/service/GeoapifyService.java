package com.transport.service;

import com.transport.config.CacheConfig;
import com.transport.config.GeoapifyConfig;
import com.transport.dto.request.CoordinateDto;
import com.transport.dto.response.GeoapifyRouteOptionDto;
import com.transport.dto.response.GeocodingPlaceDto;
import com.transport.exception.BadRequestException;
import com.transport.exception.ExternalServiceException;
import com.transport.util.GeometryUtils;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.time.Duration;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class GeoapifyService {

    private final GeoapifyConfig geoapifyConfig;
    private final ObjectMapper objectMapper;

    private RestClient apiClient;
    private RestClient tilesClient;
    private Bucket upstreamQuotaBucket;
    private Bucket tileQuotaBucket;

    @PostConstruct
    void init() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(geoapifyConfig.getTimeoutMs()));
        requestFactory.setReadTimeout(Duration.ofMillis(geoapifyConfig.getTimeoutMs()));

        this.apiClient = RestClient.builder()
                .baseUrl(geoapifyConfig.getBaseUrl())
                .requestFactory(requestFactory)
                .build();

        this.tilesClient = RestClient.builder()
                .baseUrl(geoapifyConfig.getTilesBaseUrl())
                .requestFactory(requestFactory)
                .build();

        int rps = Math.max(1, geoapifyConfig.getRateLimitPerSecond());
        this.upstreamQuotaBucket = Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(rps * 2L)
                        .refillGreedy(rps, Duration.ofSeconds(1))
                        .build())
                .build();

        // Leaflet requests 12-20 viewport tiles in parallel; allow higher burst before Caffeine caches them
        this.tileQuotaBucket = Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(30L)
                        .refillGreedy(10L, Duration.ofSeconds(1))
                        .build())
                .build();

        if (geoapifyConfig.isConfigured()) {
            log.info("Geoapify integration initialized with configured API key.");
        } else {
            log.warn("Geoapify API key (GEOAPIFY_API_KEY) is NOT configured. Map tiles and routing will return 503.");
        }
    }

    public boolean isConfigured() {
        return geoapifyConfig.isConfigured();
    }

    @Cacheable(
            value = CacheConfig.CACHE_AUTOCOMPLETE,
            key = "#text.trim().toLowerCase() + ':' + (#lat != null ? T(java.lang.Math).round(#lat * 1000.0) : 'na') + ':' + (#lon != null ? T(java.lang.Math).round(#lon * 1000.0) : 'na')"
    )
    public List<GeocodingPlaceDto> autocomplete(String text, Double lat, Double lon) {
        if (text == null || text.trim().length() < 2) {
            return List.of();
        }
        ensureConfigured();
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(geoapifyConfig.getBaseUrl())
                .path("/v1/geocode/autocomplete")
                .queryParam("text", text.trim())
                .queryParam("filter", "countrycode:in")
                .queryParam("format", "json")
                .queryParam("limit", 6)
                .queryParam("apiKey", geoapifyConfig.getApiKey());
        if (lat != null && lon != null) {
            validateCoordinates(lat, lon, "Bias location");
            builder.queryParam("bias", String.format(Locale.US, "proximity:%.6f,%.6f", lon, lat));
        }
        URI uri = builder.build().encode().toUri();
        String safeUrl = sanitizeUriForLog(uri);
        String body = executeWithRetry(safeUrl, () -> apiClient.get()
                .uri(uri)
                .retrieve()
                .body(String.class));
        return parseGeocodeResults(body);
    }

    @Cacheable(value = CacheConfig.CACHE_GEOCODE, key = "'fwd:' + #text.trim().toLowerCase()")
    public List<GeocodingPlaceDto> geocode(String text) {
        if (text == null || text.isBlank()) {
            throw new BadRequestException("Search address is required", "INVALID_ADDRESS");
        }
        ensureConfigured();
        URI uri = UriComponentsBuilder.fromUriString(geoapifyConfig.getBaseUrl())
                .path("/v1/geocode/search")
                .queryParam("text", text.trim())
                .queryParam("filter", "countrycode:in")
                .queryParam("format", "json")
                .queryParam("limit", 5)
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUri();
        String safeUrl = sanitizeUriForLog(uri);
        String body = executeWithRetry(safeUrl, () -> apiClient.get().uri(uri).retrieve().body(String.class));
        return parseGeocodeResults(body);
    }

    @Cacheable(value = CacheConfig.CACHE_GEOCODE, key = "'rev:' + T(java.lang.Math).round(#lat * 10000.0) + ':' + T(java.lang.Math).round(#lon * 10000.0)")
    public GeocodingPlaceDto reverseGeocode(double lat, double lon) {
        validateCoordinates(lat, lon, "Location");
        ensureConfigured();
        URI uri = UriComponentsBuilder.fromUriString(geoapifyConfig.getBaseUrl())
                .path("/v1/geocode/reverse")
                .queryParam("lat", String.format(Locale.US, "%.6f", lat))
                .queryParam("lon", String.format(Locale.US, "%.6f", lon))
                .queryParam("format", "json")
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUri();
        String safeUrl = sanitizeUriForLog(uri);
        String body = executeWithRetry(safeUrl, () -> apiClient.get().uri(uri).retrieve().body(String.class));
        List<GeocodingPlaceDto> results = parseGeocodeResults(body);
        if (results.isEmpty()) {
            return GeocodingPlaceDto.builder()
                    .name(String.format(Locale.US, "%.5f, %.5f", lat, lon))
                    .formattedAddress(String.format(Locale.US, "%.5f, %.5f", lat, lon))
                    .lat(lat)
                    .lon(lon)
                    .build();
        }
        return results.get(0);
    }

    @Cacheable(value = CacheConfig.CACHE_GEOCODE, key = "'places:' + #lat + ':' + #lon + ':' + #radiusMeters + ':' + #categories")
    public List<GeocodingPlaceDto> findNearbyPlaces(double lat, double lon, int radiusMeters, String categories) {
        validateCoordinates(lat, lon, "Search center");
        ensureConfigured();
        String cat = (categories == null || categories.isBlank()) ? "public_transport" : categories;
        String filter = String.format(Locale.US, "circle:%.6f,%.6f,%d", lon, lat, Math.min(Math.max(radiusMeters, 100), 10000));
        URI uri = UriComponentsBuilder.fromUriString(geoapifyConfig.getBaseUrl())
                .path("/v2/places")
                .queryParam("categories", cat)
                .queryParam("filter", filter)
                .queryParam("limit", 15)
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUri();
        String safeUrl = sanitizeUriForLog(uri);
        String body = executeWithRetry(safeUrl, () -> apiClient.get().uri(uri).retrieve().body(String.class));
        return parsePlacesGeoJson(body);
    }

    @Cacheable(value = CacheConfig.CACHE_ROUTING, key = "#waypoints.toString() + ':' + #mode + ':' + #alternatives")
    public List<GeoapifyRouteOptionDto> calculateRoute(List<CoordinateDto> waypoints, String mode, boolean alternatives) {
        if (waypoints == null || waypoints.size() < 2) {
            throw new BadRequestException("At least 2 waypoints (origin and destination) are required to calculate a route", "MISSING_WAYPOINTS");
        }
        for (int i = 0; i < waypoints.size(); i++) {
            CoordinateDto wp = waypoints.get(i);
            String label = (i == 0) ? "Origin" : (i == waypoints.size() - 1 ? "Destination" : "Waypoint " + i);
            if (wp == null) {
                throw new BadRequestException(label + " coordinates are required", "INVALID_COORDINATES");
            }
            validateCoordinates(wp.getLat(), wp.getLon(), label);
        }

        String resolvedMode = (mode == null || mode.isBlank()) ? "drive" : mode.trim().toLowerCase(Locale.ROOT);
        CoordinateDto origin = waypoints.get(0);
        CoordinateDto destination = waypoints.get(waypoints.size() - 1);
        if (!"walk".equals(resolvedMode)
                && waypoints.size() == 2
                && GeometryUtils.haversineMeters(origin.getLat(), origin.getLon(), destination.getLat(), destination.getLon()) < 10.0) {
            throw new BadRequestException(
                    "Origin and destination cannot be the same location.",
                    "IDENTICAL_ORIGIN_DESTINATION");
        }

        ensureConfigured();
        URI requestUri = buildRoutingUri(waypoints, resolvedMode, alternatives, true);
        URI sanitizedUri = buildRoutingUri(waypoints, resolvedMode, alternatives, false);
        String safeUrl = sanitizedUri.toString();

        log.info("Geoapify routing request: origin=({}, {}), destination=({}, {}), waypoints={}, url={}",
                origin.getLat(), origin.getLon(), destination.getLat(), destination.getLon(),
                waypoints.size(), safeUrl);

        ResponseEntity<String> response = executeWithRetry(upstreamQuotaBucket, safeUrl, () -> apiClient.get()
                .uri(requestUri)
                .retrieve()
                .toEntity(String.class));

        log.info("Geoapify routing HTTP status={} url={}", response.getStatusCode().value(), safeUrl);

        List<GeoapifyRouteOptionDto> options = parseRouteOptions(response.getBody());
        if (options.isEmpty()) {
            throw new ExternalServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "GEOAPIFY_NO_ROUTE",
                    "Geoapify could not find a drivable road route between the selected locations.");
        }
        return options;
    }

    /**
     * Geoapify Routing API expects waypoints in {@code lat,lon|lat,lon} order.
     * Passing a pre-built {@link URI} prevents Spring {@code RestClient} from double-encoding {@code %7C} into {@code %257C}.
     */
    public URI buildRoutingUri(List<CoordinateDto> waypoints, String mode, boolean alternatives, boolean includeApiKey) {
        String waypointsParam = waypoints.stream()
                .map(wp -> String.format(Locale.US, "%.6f,%.6f", wp.getLat(), wp.getLon()))
                .collect(Collectors.joining("|"));

        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(geoapifyConfig.getBaseUrl())
                .path("/v1/routing")
                .queryParam("waypoints", waypointsParam)
                .queryParam("mode", mode)
                .queryParam("format", "geojson");
        if (alternatives && waypoints.size() == 2) {
            builder.queryParam("alternatives", 2);
        }
        if (includeApiKey) {
            builder.queryParam("apiKey", geoapifyConfig.getApiKey());
        }
        return builder.build().encode().toUri();
    }

    public GeoapifyRouteOptionDto calculateWalkingRoute(CoordinateDto from, CoordinateDto to) {
        List<GeoapifyRouteOptionDto> options = calculateRoute(List.of(from, to), "walk", false);
        return options.get(0);
    }

    public List<GeoapifyRouteOptionDto> mapMatchTrace(List<CoordinateDto> tracePoints) {
        if (tracePoints == null || tracePoints.size() < 2) {
            return List.of();
        }
        ensureConfigured();
        List<Map<String, Object>> waypoints = new ArrayList<>();
        for (CoordinateDto pt : tracePoints) {
            validateCoordinates(pt.getLat(), pt.getLon(), "Trace point");
            waypoints.add(Map.of("location", List.of(pt.getLon(), pt.getLat())));
        }
        Map<String, Object> payload = Map.of(
                "mode", "drive",
                "waypoints", waypoints
        );
        URI uri = UriComponentsBuilder.fromUriString(geoapifyConfig.getBaseUrl())
                .path("/v1/mapmatching")
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUri();
        String safeUrl = sanitizeUriForLog(uri);
        String body = executeWithRetry(safeUrl, () -> apiClient.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(String.class));
        return parseRouteOptions(body);
    }

    @Cacheable(value = CacheConfig.CACHE_TILES, key = "#z + ':' + #x + ':' + #y")
    public byte[] fetchTilePng(int z, int x, int y) {
        if (z < 0 || z > 20 || x < 0 || y < 0) {
            throw new BadRequestException("Invalid map tile coordinates", "INVALID_TILE_COORDS");
        }
        ensureConfigured();
        URI uri = UriComponentsBuilder.fromUriString(geoapifyConfig.getTilesBaseUrl())
                .pathSegment("v1", "tile", "osm-bright", String.valueOf(z), String.valueOf(x), y + ".png")
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUri();
        String safeUrl = sanitizeUriForLog(uri);
        return executeWithRetry(tileQuotaBucket, safeUrl, () -> tilesClient.get()
                .uri(uri)
                .retrieve()
                .body(byte[].class));
    }

    private void validateCoordinates(Double lat, Double lon, String label) {
        if (lat == null || lon == null) {
            throw new BadRequestException(label + " latitude and longitude are required", "INVALID_COORDINATES");
        }
        if (!Double.isFinite(lat) || !Double.isFinite(lon)) {
            throw new BadRequestException(label + " coordinates must be finite numbers", "INVALID_COORDINATES");
        }
        if (lat < -90.0 || lat > 90.0) {
            throw new BadRequestException(label + " latitude must be between -90 and 90", "INVALID_COORDINATES");
        }
        if (lon < -180.0 || lon > 180.0) {
            throw new BadRequestException(label + " longitude must be between -180 and 180", "INVALID_COORDINATES");
        }
    }

    private String sanitizeUriForLog(URI uri) {
        return UriComponentsBuilder.fromUri(uri)
                .replaceQueryParam("apiKey")
                .build(true)
                .toUriString();
    }

    private String redactApiKey(String text) {
        if (text == null || text.isBlank()) {
            return "<empty>";
        }
        String key = geoapifyConfig.getApiKey();
        if (key != null && !key.isBlank()) {
            return text.replace(key, "[REDACTED]");
        }
        return text;
    }

    private void ensureConfigured() {
        if (!geoapifyConfig.isConfigured()) {
            throw new ExternalServiceException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "GEOAPIFY_NOT_CONFIGURED",
                    "Geoapify API key (GEOAPIFY_API_KEY) is not configured on the backend.");
        }
    }

    private <T> T executeWithRetry(String safeUrl, Supplier<T> call) {
        return executeWithRetry(upstreamQuotaBucket, safeUrl, call);
    }

    private <T> T executeWithRetry(Bucket bucket, String safeUrl, Supplier<T> call) {
        if (!bucket.tryConsume(1)) {
            throw new ExternalServiceException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "GEOAPIFY_LOCAL_THROTTLE",
                    "Geoapify request rate limit reached. Please retry in a moment.");
        }

        int maxAttempts = Math.max(1, geoapifyConfig.getMaxRetries() + 1);
        ExternalServiceException lastEx = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return call.get();
            } catch (RestClientResponseException ex) {
                HttpStatusCode status = ex.getStatusCode();
                int code = status.value();
                String errorBody = redactApiKey(ex.getResponseBodyAsString());
                log.warn("Geoapify HTTP error status={} attempt={} url={} body={}", code, attempt, safeUrl, errorBody);
                if (code == 400) {
                    throw new ExternalServiceException(HttpStatus.BAD_REQUEST, "GEOAPIFY_BAD_REQUEST",
                            "Routing provider rejected the location parameters (HTTP 400). Verify coordinates are valid road locations.");
                } else if (code == 401 || code == 403) {
                    throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "GEOAPIFY_AUTH_ERROR",
                            "Geoapify rejected the backend API credentials (HTTP " + code + "). Check GEOAPIFY_API_KEY configuration.");
                } else if (code == 429) {
                    throw new ExternalServiceException(HttpStatus.TOO_MANY_REQUESTS, "GEOAPIFY_QUOTA_EXCEEDED",
                            "Geoapify upstream quota limit exceeded. Please try again shortly.");
                }
                lastEx = new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE, "GEOAPIFY_UPSTREAM_ERROR",
                        "Geoapify routing service returned status " + code);
            } catch (RestClientException ex) {
                log.warn("Geoapify connection error attempt={} url={} error={}", attempt, safeUrl, ex.getMessage());
                lastEx = new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE, "GEOAPIFY_UNAVAILABLE",
                        "Unable to reach Geoapify location service.");
            }
        }
        throw lastEx;
    }

    private List<GeocodingPlaceDto> parseGeocodeResults(String json) {
        if (json == null || json.isBlank()) return List.of();
        JsonNode root = objectMapper.readTree(json);
        JsonNode results = root.path("results");
        if (!results.isArray()) return List.of();

        List<GeocodingPlaceDto> list = new ArrayList<>();
        for (JsonNode node : results) {
            if (!node.has("lat") || !node.has("lon")) continue;
            String formatted = node.path("formatted").asString("");
            String name = node.path("name").asString("");
            if (name.isBlank()) {
                name = node.path("address_line1").asString(formatted);
            }
            list.add(GeocodingPlaceDto.builder()
                    .placeId(node.path("place_id").asString(""))
                    .name(name)
                    .formattedAddress(formatted)
                    .city(node.path("city").asString(node.path("town").asString(node.path("village").asString(""))))
                    .state(node.path("state").asString(""))
                    .country(node.path("country").asString(""))
                    .lat(node.path("lat").asDouble())
                    .lon(node.path("lon").asDouble())
                    .category(node.path("result_type").asString(""))
                    .build());
        }
        return list;
    }

    private List<GeocodingPlaceDto> parsePlacesGeoJson(String json) {
        if (json == null || json.isBlank()) return List.of();
        JsonNode root = objectMapper.readTree(json);
        JsonNode features = root.path("features");
        if (!features.isArray()) return List.of();

        List<GeocodingPlaceDto> list = new ArrayList<>();
        for (JsonNode f : features) {
            JsonNode props = f.path("properties");
            JsonNode coords = f.path("geometry").path("coordinates");
            if (!coords.isArray() || coords.size() < 2) continue;
            list.add(GeocodingPlaceDto.builder()
                    .placeId(props.path("place_id").asString(""))
                    .name(props.path("name").asString(props.path("formatted").asString("Transit Stop")))
                    .formattedAddress(props.path("formatted").asString(""))
                    .city(props.path("city").asString(""))
                    .state(props.path("state").asString(""))
                    .country(props.path("country").asString(""))
                    .lon(coords.get(0).asDouble())
                    .lat(coords.get(1).asDouble())
                    .category(props.path("categories").isArray() && !props.path("categories").isEmpty()
                            ? props.path("categories").get(0).asString("") : "")
                    .build());
        }
        return list;
    }

    private List<GeoapifyRouteOptionDto> parseRouteOptions(String json) {
        if (json == null || json.isBlank()) return List.of();
        JsonNode root = objectMapper.readTree(json);
        JsonNode features = root.path("features");
        if (!features.isArray()) return List.of();

        List<GeoapifyRouteOptionDto> options = new ArrayList<>();
        int index = 0;
        for (JsonNode feature : features) {
            JsonNode geom = feature.path("geometry");
            JsonNode props = feature.path("properties");
            String type = geom.path("type").asString("");
            JsonNode coordsNode = geom.path("coordinates");

            List<List<List<Double>>> lines = new ArrayList<>();
            if ("LineString".equalsIgnoreCase(type)) {
                lines.add(parseCoordArray(coordsNode));
            } else if ("MultiLineString".equalsIgnoreCase(type)) {
                for (JsonNode lineNode : coordsNode) {
                    List<List<Double>> parsed = parseCoordArray(lineNode);
                    if (parsed.size() >= 2) {
                        lines.add(parsed);
                    }
                }
            }
            if (lines.isEmpty() || lines.get(0).size() < 2) {
                continue;
            }

            List<GeoapifyRouteOptionDto.RouteLegDto> legs = new ArrayList<>();
            JsonNode legsNode = props.path("legs");
            if (legsNode.isArray()) {
                for (JsonNode leg : legsNode) {
                    legs.add(GeoapifyRouteOptionDto.RouteLegDto.builder()
                            .distanceMeters(leg.path("distance").asDouble(0.0))
                            .durationSeconds(leg.path("time").asDouble(0.0))
                            .build());
                }
            }

            options.add(GeoapifyRouteOptionDto.builder()
                    .index(index++)
                    .distanceMeters(props.path("distance").asDouble(0.0))
                    .estimatedDurationSeconds((int) Math.round(props.path("time").asDouble(0.0)))
                    .geometryType(type)
                    .coordinates(lines)
                    .legs(legs)
                    .build());
        }
        return options;
    }

    private List<List<Double>> parseCoordArray(JsonNode array) {
        List<List<Double>> points = new ArrayList<>();
        if (!array.isArray()) return points;
        for (JsonNode pt : array) {
            if (pt.isArray() && pt.size() >= 2) {
                points.add(List.of(pt.get(0).asDouble(), pt.get(1).asDouble()));
            }
        }
        return points;
    }
}
