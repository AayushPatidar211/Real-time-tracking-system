import api from './api';

function normalizeCoord(point, label) {
  if (!point || point.lat === null || point.lat === undefined || point.lon === null || point.lon === undefined) {
    throw new Error(`${label} coordinates are required.`);
  }
  const lat = Number(point.lat);
  const lon = Number(point.lon);
  if (!Number.isFinite(lat) || lat < -90 || lat > 90) {
    throw new Error(`${label} latitude must be a finite number between -90 and 90.`);
  }
  if (!Number.isFinite(lon) || lon < -180 || lon > 180) {
    throw new Error(`${label} longitude must be a finite number between -180 and 180.`);
  }
  return {
    name: point.name || label,
    lat,
    lon,
  };
}

export const routeService = {
  async previewRoute(payload) {
    const start = normalizeCoord(payload?.start, 'Origin');
    const destination = normalizeCoord(payload?.destination, 'Destination');
    const stops = Array.isArray(payload?.stops)
      ? payload.stops.map((s, idx) => {
          const norm = normalizeCoord(s, s.stopName || `Stop ${idx + 1}`);
          return {
            ...s,
            lat: norm.lat,
            lon: norm.lon,
          };
        })
      : [];

    const res = await api.post('/routes/preview', {
      ...payload,
      start,
      destination,
      stops,
    });
    return res.data.data;
  },

  async createRoute(payload) {
    const res = await api.post('/routes', payload);
    return res.data.data;
  },

  async getMyRoutes() {
    const res = await api.get('/routes/my-routes');
    return res.data.data;
  },

  async getRoute(id) {
    const res = await api.get(`/routes/${id}`);
    return res.data.data;
  },

  async updateRoute(id, payload) {
    const res = await api.patch(`/routes/${id}`, payload);
    return res.data.data;
  },

  async confirmRoute(id) {
    const res = await api.post(`/routes/${id}/confirm`);
    return res.data.data;
  },

  async deleteRoute(id) {
    await api.delete(`/routes/${id}`);
  },
};
