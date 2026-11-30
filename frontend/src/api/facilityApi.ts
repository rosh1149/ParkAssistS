import { apiClient } from './client';
import type { Facility, UpdateFacilityRequest } from '../types';

export const facilityApi = {
  getMyFacility: async (): Promise<Facility> => {
    const res = await apiClient.get<Facility>('/facilities/me');
    return res.data;
  },

  updateMyFacility: async (data: UpdateFacilityRequest): Promise<Facility> => {
    const res = await apiClient.put<Facility>('/facilities/me', data);
    return res.data;
  },
};
