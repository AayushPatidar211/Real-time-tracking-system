import api from './api';

export const routeService = {
  async previewRoute(payload) {
    const res = await api.post('/routes/preview', payload);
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
