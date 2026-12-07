import axios from 'axios';

export const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8083';
export const WS_URL = import.meta.env.VITE_WS_URL || API_URL;
export const TOKEN_KEY = 'studyrooms_token';

const api = axios.create({
  baseURL: API_URL,
  headers: { 'Content-Type': 'application/json' }
});

// Attach the JWT to every request that needs it.
api.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Expired/invalid token -> clear it and send the user to the login page.
api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;
    const url = error.config?.url || '';
    const isAuthCall = url.includes('/api/auth/login') || url.includes('/api/auth/register');

    if (status === 401 && !isAuthCall) {
      localStorage.removeItem(TOKEN_KEY);
      if (window.location.pathname !== '/login') {
        window.location.assign('/login');
      }
    }
    return Promise.reject(error);
  }
);

/** Turns any API/validation error into a single readable sentence. */
export function apiErrorMessage(error, fallback = 'Something went wrong. Please try again.') {
  const data = error?.response?.data;
  if (!data) return error?.message || fallback;
  if (data.fieldErrors && Object.keys(data.fieldErrors).length > 0) {
    return Object.values(data.fieldErrors)[0];
  }
  return data.message || data.error || fallback;
}

export default api;
