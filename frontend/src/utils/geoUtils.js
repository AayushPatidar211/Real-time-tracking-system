/**
 * Converts GeoJSON coordinates ([lon, lat] arrays inside LineString/MultiLineString parts)
 * to Leaflet LatLng arrays ([lat, lon]).
 */
export function geoJsonLinesToLeaflet(lines) {
  if (!Array.isArray(lines)) return [];
  return lines
    .filter((line) => Array.isArray(line) && line.length >= 2)
    .map((line) => line.map(([lon, lat]) => [lat, lon]));
}

export function flattenLeafletPoints(leafletLines) {
  if (!Array.isArray(leafletLines)) return [];
  const points = [];
  for (const line of leafletLines) {
    for (const pt of line) {
      points.push(pt);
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
