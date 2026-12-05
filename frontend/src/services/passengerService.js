import api from './api';

export const passengerService = {
  async searchBuses(pickup, destination) {
    const res = await api.post('/passenger/search', { pickup, destination });
    return res.data.data;
  },

  async startTracking(tripId, pickup, destination) {
    const res = await api.post('/passenger/tracking/start', { tripId, pickup, destination });
    return res.data.data;
  },

  async getActiveTracking() {
    const res = await api.get('/passenger/tracking/active');
    return res.data.data;
  },

  async stopTracking(trackingId) {
    const res = await api.post(`/passenger/tracking/${trackingId}/stop`);
    return res.data.data;
  },

  async getHistory(page = 0, size = 10) {
    const res = await api.get(`/passenger/history?page=${page}&size=${size}`);
    return res.data.data;
  },

  async getHistoryDetail(id) {
    const res = await api.get(`/passenger/history/${id}`);
    return res.data.data;
  },

  async deleteHistory(id) {
    await api.delete(`/passenger/history/${id}`);
  },
};

export const pickupService = {
  async createRequest(payload) {
    const res = await api.post('/pickup-requests', payload);
    return res.data.data;
  },

  async getMyRequests(page = 0, size = 10) {
    const res = await api.get(`/pickup-requests/my-requests?page=${page}&size=${size}`);
    return res.data.data;
  },

  async respond(id, status) {
    const res = await api.patch(`/pickup-requests/${id}/respond`, { status });
    return res.data.data;
  },

  async cancel(id) {
    const res = await api.patch(`/pickup-requests/${id}/cancel`);
    return res.data.data;
  },
};

export const locationApiService = {
  async autocomplete(text, lat, lon) {
    const params = new URLSearchParams({ text });
    if (lat != null && lon != null) {
      params.set('lat', String(lat));
      params.set('lon', String(lon));
    }
    const res = await api.get(`/locations/autocomplete?${params.toString()}`);
    return res.data.data;
  },

  async geocode(text) {
    const res = await api.get(`/locations/geocode?text=${encodeURIComponent(text)}`);
    return res.data.data;
  },

  async reverse(lat, lon) {
    const res = await api.get(`/locations/reverse?lat=${lat}&lon=${lon}`);
    return res.data.data;
  },

  async nearbyPlaces(lat, lon, radiusMeters = 1000) {
    const res = await api.get(`/locations/places?lat=${lat}&lon=${lon}&radiusMeters=${radiusMeters}`);
    return res.data.data;
  },

  async walkingRoute(origin, destination) {
    const res = await api.post('/locations/walking-route', { origin, destination });
    return res.data.data;
  },
};
