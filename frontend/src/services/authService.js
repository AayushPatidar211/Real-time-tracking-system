import api, { tokenStorage } from './api';

export const authService = {
  async register(payload) {
    const res = await api.post('/auth/register', payload);
    const data = res.data.data;
    tokenStorage.setSession(data);
    return data;
  },

  async login(payload) {
    const res = await api.post('/auth/login', payload);
    const data = res.data.data;
    tokenStorage.setSession(data);
    return data;
  },

  async googleAuth(idToken, role) {
    const res = await api.post('/auth/google', { idToken, role });
    const data = res.data.data;
    tokenStorage.setSession(data);
    return data;
  },

  async logout() {
    const refreshToken = tokenStorage.getRefreshToken();
    try {
      await api.post('/auth/logout', refreshToken ? { refreshToken } : {});
    } finally {
      tokenStorage.clear();
    }
  },

  async me() {
    const res = await api.get('/auth/me');
    const user = res.data.data;
    tokenStorage.setSession({ user });
    return user;
  },

  async updateProfile(payload) {
    const res = await api.patch('/auth/profile', payload);
    const user = res.data.data;
    tokenStorage.setSession({ user });
    return user;
  },

  async changePassword(payload) {
    const res = await api.patch('/auth/change-password', payload);
    tokenStorage.clear();
    return res.data;
  },
};
