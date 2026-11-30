import axios, { type AxiosError } from 'axios';
import type { ApiError } from '../types';

export const API_BASE_URL = import.meta.env.VITE_API_URL || '';

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  const token = localStorage.getItem('parkassist_jwt');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiError>) => {
    if (error.response?.status === 401) {
      if (!window.location.pathname.includes('/login') && !window.location.pathname.includes('/onboarding')) {
        localStorage.removeItem('parkassist_jwt');
        localStorage.removeItem('parkassist_user');
        window.location.href = '/login';
      }
    }
    return Promise.reject(error);
  }
);

export function getErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error) && error.response?.data) {
    const data = error.response.data as ApiError;
    const validationMessages = Array.isArray(data.details)
      ? data.details.flatMap((detail: unknown) => {
          if (
            typeof detail === 'object' &&
            detail !== null &&
            'field' in detail &&
            'message' in detail &&
            typeof detail.field === 'string' &&
            typeof detail.message === 'string'
          ) {
            return [`${detail.field}: ${detail.message}`];
          }
          return [];
        })
      : [];
    if (data.message) {
      return validationMessages.length
        ? `${data.message} ${validationMessages.join(' ')}`
        : data.message;
    }
    if (data.code) {
      return `Error (${data.code}): ${data.status}`;
    }
  }
  if (error instanceof Error) {
    return error.message;
  }
  return 'An unexpected error occurred. Please try again.';
}
