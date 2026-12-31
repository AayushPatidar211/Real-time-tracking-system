/**
 * Converts GeoJSON coordinates ([lon, lat] arrays inside LineString/MultiLineString parts)
 * to Leaflet LatLng arrays ([lat, lon]).
 */
function toFiniteNumber(val) {
  if (typeof val === 'number') return Number.isFinite(val) ? val : null;
  if (typeof val === 'string' && val.trim() !== '') {
    const parsed = Number(val);
    return Number.isFinite(parsed) ? parsed : null;
  }
  return null;
}

export function isValidLatLon(lat, lon) {
  return (
    typeof lat === 'number' &&
    typeof lon === 'number' &&
    Number.isFinite(lat) &&
    Number.isFinite(lon) &&
    lat >= -90 &&
    lat <= 90 &&
    lon >= -180 &&
    lon <= 180
  );
}

export function toLeafletLatLng(lat, lon) {
  const nLat = toFiniteNumber(lat);
  const nLon = toFiniteNumber(lon);
  if (nLat === null || nLon === null || !isValidLatLon(nLat, nLon)) {
    return null;
  }
  return [nLat, nLon];
}

export function geoJsonLinesToLeaflet(lines) {
  if (!Array.isArray(lines)) return [];
  return lines
    .filter((line) => Array.isArray(line) && line.length >= 2)
    .map((line) =>
      line
        .map((pair) => {
          if (!Array.isArray(pair) || pair.length < 2) return null;
          return toLeafletLatLng(pair[1], pair[0]);
        })
        .filter(Boolean)
    )
    .filter((line) => line.length >= 2);
}

export function flattenLeafletPoints(leafletLines) {
  if (!Array.isArray(leafletLines)) return [];
  const points = [];
  for (const line of leafletLines) {
    if (!Array.isArray(line)) continue;
    for (const pt of line) {
      if (Array.isArray(pt) && pt.length >= 2 && isValidLatLon(pt[0], pt[1])) {
        points.push([pt[0], pt[1]]);
      }
    }
  }
  return points;
}

export function haversineMeters(lat1, lon1, lat2, lon2) {
  const R = 6371000;
  const toRad = (d) => (d * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export function getApiBaseUrl() {
  return import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';
}

export function getWsUrl() {
  return import.meta.env.VITE_WS_URL || 'ws://localhost:8080/ws';
}

export function getTileUrlTemplate() {
  return `${getApiBaseUrl()}/locations/tiles/{z}/{x}/{y}.png`;
}
