import api from './api';

export const tripService = {
  async startTrip(payload) {
    const res = await api.post('/trips/start', payload);
    return res.data.data;
  },

  async getActiveTrip() {
    const res = await api.get('/trips/active');
    return res.data.data;
  },

  async getTrip(id) {
    const res = await api.get(`/trips/${id}`);
    return res.data.data;
  },

  async getHistory(page = 0, size = 10) {
    const res = await api.get(`/trips/history?page=${page}&size=${size}`);
    return res.data.data;
  },

  async stopTrip(id) {
    const res = await api.post(`/trips/${id}/stop`);
    return res.data.data;
  },

  async interruptTrip(id, reason) {
    const res = await api.post(`/trips/${id}/interrupt`, { reason });
    return res.data.data;
  },

  async updateTripRoute(id, payload) {
    const res = await api.post(`/trips/${id}/update-route`, payload);
    return res.data.data;
  },

  async sendLocationRest(id, payload) {
    const res = await api.post(`/trips/${id}/location`, payload);
    return res.data.data;
  },
};
