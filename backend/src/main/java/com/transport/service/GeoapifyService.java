package com.transport.service;

import com.transport.config.CacheConfig;
import com.transport.config.GeoapifyConfig;
import com.transport.dto.request.CoordinateDto;
import com.transport.dto.response.GeoapifyRouteOptionDto;
import com.transport.dto.response.GeocodingPlaceDto;
import com.transport.exception.BadRequestException;
import com.transport.exception.ExternalServiceException;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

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
    }

    @Cacheable(value = CacheConfig.CACHE_AUTOCOMPLETE, key = "#text.trim().toLowerCase() + ':' + #lat + ':' + #lon")
    public List<GeocodingPlaceDto> autocomplete(String text, Double lat, Double lon) {
        if (text == null || text.trim().length() < 2) {
            return List.of();
        }
        ensureConfigured();
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/v1/geocode/autocomplete")
                .queryParam("text", text.trim())
                .queryParam("filter", "countrycode:in")
                .queryParam("format", "json")
                .queryParam("limit", 6)
                .queryParam("apiKey", geoapifyConfig.getApiKey());
        if (lat != null && lon != null) {
            builder.queryParam("bias", String.format(Locale.US, "proximity:%.6f,%.6f", lon, lat));
        }
        String body = executeWithRetry(() -> apiClient.get()
                .uri(builder.build().encode().toUriString())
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
        String uri = UriComponentsBuilder.fromPath("/v1/geocode/search")
                .queryParam("text", text.trim())
                .queryParam("filter", "countrycode:in")
                .queryParam("format", "json")
                .queryParam("limit", 5)
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUriString();
        String body = executeWithRetry(() -> apiClient.get().uri(uri).retrieve().body(String.class));
        return parseGeocodeResults(body);
    }

    @Cacheable(value = CacheConfig.CACHE_GEOCODE, key = "'rev:' + T(java.lang.Math).round(#lat * 10000.0) + ':' + T(java.lang.Math).round(#lon * 10000.0)")
    public GeocodingPlaceDto reverseGeocode(double lat, double lon) {
        ensureConfigured();
        String uri = UriComponentsBuilder.fromPath("/v1/geocode/reverse")
                .queryParam("lat", String.format(Locale.US, "%.6f", lat))
                .queryParam("lon", String.format(Locale.US, "%.6f", lon))
                .queryParam("format", "json")
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUriString();
        String body = executeWithRetry(() -> apiClient.get().uri(uri).retrieve().body(String.class));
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
        ensureConfigured();
        String cat = (categories == null || categories.isBlank()) ? "public_transport" : categories;
        String filter = String.format(Locale.US, "circle:%.6f,%.6f,%d", lon, lat, Math.min(Math.max(radiusMeters, 100), 10000));
        String uri = UriComponentsBuilder.fromPath("/v2/places")
                .queryParam("categories", cat)
                .queryParam("filter", filter)
                .queryParam("limit", 15)
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUriString();
        String body = executeWithRetry(() -> apiClient.get().uri(uri).retrieve().body(String.class));
        return parsePlacesGeoJson(body);
    }

    @Cacheable(value = CacheConfig.CACHE_ROUTING, key = "#waypoints.toString() + ':' + #mode + ':' + #alternatives")
    public List<GeoapifyRouteOptionDto> calculateRoute(List<CoordinateDto> waypoints, String mode, boolean alternatives) {
        if (waypoints == null || waypoints.size() < 2) {
            throw new BadRequestException("At least 2 waypoints are required to calculate a route");
        }
        ensureConfigured();
        String resolvedMode = (mode == null || mode.isBlank()) ? "drive" : mode.trim().toLowerCase(Locale.ROOT);
        String waypointsParam = waypoints.stream()
                .map(wp -> String.format(Locale.US, "%.6f,%.6f", wp.getLat(), wp.getLon()))
                .collect(Collectors.joining("|"));

        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/v1/routing")
                .queryParam("waypoints", waypointsParam)
                .queryParam("mode", resolvedMode)
                .queryParam("format", "geojson")
                .queryParam("apiKey", geoapifyConfig.getApiKey());
        if (alternatives && waypoints.size() == 2) {
            builder.queryParam("alternatives", 2);
        }

        String body = executeWithRetry(() -> apiClient.get()
                .uri(builder.build().encode().toUriString())
                .retrieve()
                .body(String.class));

        List<GeoapifyRouteOptionDto> options = parseRouteOptions(body);
        if (options.isEmpty()) {
            throw new ExternalServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "GEOAPIFY_NO_ROUTE",
                    "Geoapify could not find a drivable road route between the selected locations.");
        }
        return options;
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
            waypoints.add(Map.of("location", List.of(pt.getLon(), pt.getLat())));
        }
        Map<String, Object> payload = Map.of(
                "mode", "drive",
                "waypoints", waypoints
        );
        String uri = UriComponentsBuilder.fromPath("/v1/mapmatching")
                .queryParam("apiKey", geoapifyConfig.getApiKey())
                .build()
                .encode()
                .toUriString();
        String body = executeWithRetry(() -> apiClient.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(String.class));
        return parseRouteOptions(body);
    }

    @Cacheable(value = CacheConfig.CACHE_TILES, key = "#z + ':' + #x + ':' + #y")
    public byte[] fetchTilePng(int z, int x, int y) {
        ensureConfigured();
        String uri = String.format("/v1/tile/osm-bright/%d/%d/%d.png?apiKey=%s",
                z, x, y, geoapifyConfig.getApiKey());
        return executeWithRetry(() -> tilesClient.get()
                .uri(uri)
                .retrieve()
                .body(byte[].class));
    }

    private void ensureConfigured() {
        if (!geoapifyConfig.isConfigured()) {
            throw new ExternalServiceException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "GEOAPIFY_NOT_CONFIGURED",
                    "Geoapify API key (GEOAPIFY_API_KEY) is not configured on the backend.");
        }
    }

    private <T> T executeWithRetry(Supplier<T> call) {
        if (!upstreamQuotaBucket.tryConsume(1)) {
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
                log.warn("Geoapify HTTP error {} on attempt {}", code, attempt);
                if (code == 400) {
                    throw new ExternalServiceException(HttpStatus.BAD_REQUEST, "GEOAPIFY_BAD_REQUEST",
                            "Invalid location parameters sent to routing provider.");
                } else if (code == 401 || code == 403) {
                    throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "GEOAPIFY_AUTH_ERROR",
                            "Geoapify rejected the API credentials.");
                } else if (code == 429) {
                    throw new ExternalServiceException(HttpStatus.TOO_MANY_REQUESTS, "GEOAPIFY_QUOTA_EXCEEDED",
                            "Geoapify upstream quota limit exceeded. Please try again shortly.");
                }
                lastEx = new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE, "GEOAPIFY_UPSTREAM_ERROR",
                        "Geoapify routing service returned status " + code);
            } catch (RestClientException ex) {
                log.warn("Geoapify connection error on attempt {}: {}", attempt, ex.getMessage());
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
