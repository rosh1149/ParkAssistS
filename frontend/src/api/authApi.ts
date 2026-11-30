import { apiClient } from './client';
import type {
  LoginResponse,
  OnboardingRequest,
  OnboardingResponse,
  AuthenticatedUser,
} from '../types';

export const authApi = {
  login: async (username: string, password: string): Promise<LoginResponse> => {
    const res = await apiClient.post<LoginResponse>('/auth/login', { username, password });
    return res.data;
  },

  onboard: async (data: OnboardingRequest): Promise<OnboardingResponse> => {
    const res = await apiClient.post<OnboardingResponse>('/auth/onboarding', data);
    return res.data;
  },

  getCurrentUser: async (): Promise<AuthenticatedUser> => {
    const res = await apiClient.get<AuthenticatedUser>('/auth/me');
    return res.data;
  },
};
