import { apiClient } from './client';
import type {
  LoginResponse,
  MyFacility,
  OnboardingRequest,
  OnboardingResponse,
  AuthenticatedUser,
} from '../types';

export const authApi = {
  login: async (username: string, password: string, captchaId?: string, captchaAnswer?: string): Promise<LoginResponse> => {
    const res = await apiClient.post<LoginResponse>('/auth/login', { username, password, captchaId, captchaAnswer });
    return res.data;
  },

  verifyMfa: async (mfaToken: string, code: string): Promise<LoginResponse> => {
    const res = await apiClient.post<LoginResponse>('/auth/mfa/verify', { mfaToken, code });
    return res.data;
  },

  onboard: async (data: OnboardingRequest): Promise<OnboardingResponse> => {
    const res = await apiClient.post<OnboardingResponse>('/auth/onboarding', data);
    return res.data;
  },

  onboardingStatus: async (): Promise<{ initialSetupRequired: boolean; existingFacilitiesCount: number }> => {
    const res = await apiClient.get('/auth/onboarding/status');
    return res.data;
  },

  getCurrentUser: async (): Promise<AuthenticatedUser> => {
    const res = await apiClient.get<AuthenticatedUser>('/auth/me');
    return res.data;
  },

  myFacilities: async (): Promise<MyFacility[]> => {
    const res = await apiClient.get<MyFacility[]>('/auth/facilities');
    return res.data;
  },

  switchFacility: async (facilityId: string): Promise<LoginResponse> => {
    const res = await apiClient.post<LoginResponse>('/auth/switch-facility', { facilityId });
    return res.data;
  },

  /** Sends the token explicitly because the caller clears the stored session straight away. */
  logout: async (token: string): Promise<void> => {
    await apiClient.post('/auth/logout', undefined, { headers: { Authorization: `Bearer ${token}` } });
  },
};
