import axios from 'axios';
import { getApiBaseUrl } from '../utils/geoUtils';

const ACCESS_TOKEN_KEY = 'rt_access_token';
const REFRESH_TOKEN_KEY = 'rt_refresh_token';
const USER_KEY = 'rt_user';

export const tokenStorage = {
  getAccessToken: () => sessionStorage.getItem(ACCESS_TOKEN_KEY) || localStorage.getItem(ACCESS_TOKEN_KEY),
  getRefreshToken: () => localStorage.getItem(REFRESH_TOKEN_KEY),
  getUser: () => {
    try {
      const raw = localStorage.getItem(USER_KEY);
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  },
  setSession: ({ accessToken, refreshToken, user }) => {
    if (accessToken) {
      sessionStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
      localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
    }
    if (refreshToken) {
      localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
    }
    if (user) {
      localStorage.setItem(USER_KEY, JSON.stringify(user));
    }
  },
  clear: () => {
    sessionStorage.removeItem(ACCESS_TOKEN_KEY);
    localStorage.removeItem(ACCESS_TOKEN_KEY);
    localStorage.removeItem(REFRESH_TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
  },
};

const api = axios.create({
  baseURL: getApiBaseUrl(),
  withCredentials: true,
  timeout: 60000,
  headers: {
    'Content-Type': 'application/json',
  },
});

let refreshPromise = null;

export async function refreshAccessToken() {
  if (refreshPromise) return refreshPromise;
  const refreshToken = tokenStorage.getRefreshToken();
  refreshPromise = axios
    .post(
      `${getApiBaseUrl()}/auth/refresh`,
      refreshToken ? { refreshToken } : {},
      { withCredentials: true, timeout: 10000 }
    )
    .then((res) => {
      const data = res.data?.data;
      if (!data?.accessToken) {
        throw new Error('Failed to refresh session');
      }
      tokenStorage.setSession(data);
      return data.accessToken;
    })
    .finally(() => {
      refreshPromise = null;
    });
  return refreshPromise;
}

api.interceptors.request.use((config) => {
  const token = tokenStorage.getAccessToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config;
    if (
      error.response?.status === 401 &&
      original &&
      !original._retry &&
      !original.url?.includes('/auth/login') &&
      !original.url?.includes('/auth/register') &&
      !original.url?.includes('/auth/google') &&
      !original.url?.includes('/auth/refresh')
    ) {
      const hasSession = Boolean(
        tokenStorage.getAccessToken() || tokenStorage.getRefreshToken() || tokenStorage.getUser()
      );
      if (!hasSession) {
        return Promise.reject(error);
      }
      original._retry = true;
      try {
        const newAccessToken = await refreshAccessToken();
        original.headers.Authorization = `Bearer ${newAccessToken}`;
        return api(original);
      } catch (refreshError) {
        tokenStorage.clear();
        window.dispatchEvent(new CustomEvent('rt:session-expired'));
        return Promise.reject(refreshError);
      }
    }
    return Promise.reject(error);
  }
);

export function extractErrorMessage(err, fallback = 'Something went wrong. Please try again.') {
  if (err?.response?.data?.message) return err.response.data.message;
  if (err?.code === 'ECONNABORTED') return 'Request timed out. The server may be waking up—please retry.';
  if (!err?.response && err?.message === 'Network Error') {
    return 'Network error: Unable to reach the server. Check your internet connection.';
  }
  return err?.message || fallback;
}

export default api;
