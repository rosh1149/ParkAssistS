import { apiClient } from './client';
import type { StaffMember, CreateStaffRequest, UpdateStaffRequest } from '../types';

export const staffApi = {
  listStaff: async (): Promise<StaffMember[]> => {
    const res = await apiClient.get<StaffMember[]>('/staff');
    return res.data;
  },

  createStaff: async (data: CreateStaffRequest): Promise<StaffMember> => {
    const res = await apiClient.post<StaffMember>('/staff', data);
    return res.data;
  },

  updateStaff: async (userId: string, data: UpdateStaffRequest): Promise<StaffMember> => {
    const res = await apiClient.put<StaffMember>(`/staff/${userId}`, data);
    return res.data;
  },
};
