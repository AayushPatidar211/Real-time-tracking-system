import api from './api';

export const busService = {
  async createBus(payload) {
    const res = await api.post('/buses', payload);
    return res.data.data;
  },

  async getMyBuses() {
    const res = await api.get('/buses/my-buses');
    return res.data.data;
  },

  async getBus(id) {
    const res = await api.get(`/buses/${id}`);
    return res.data.data;
  },

  async updateBus(id, payload) {
    const res = await api.patch(`/buses/${id}`, payload);
    return res.data.data;
  },

  async deleteBus(id) {
    await api.delete(`/buses/${id}`);
  },
};
