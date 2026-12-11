import axios from 'axios';

export const api = axios.create({ baseURL: '/api', timeout: 15000 });
api.interceptors.request.use(config => {
  const token = sessionStorage.getItem('sq-token');
  if (token) config.headers.Authorization = 'Bearer ' + token;
  return config;
});

export const errorText = error => error.response?.data?.detail ||
  (error.response?.status === 401 ? 'Please sign in again.' :
    error.response?.status === 403 ? 'You do not have access to this action.' :
    'Something went wrong. Please try again.');

export const money = value => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency: 'INR', maximumFractionDigits: 2, minimumFractionDigits: 0
}).format(value ?? 0);

export const date = value => value ? new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium'
}).format(new Date(value)) : '—';

export const statusText = status => status?.toLowerCase().replaceAll('_', ' ').replace(/^./, c => c.toUpperCase());

