import { apiClient } from './client';
import type {
  FacilitySummaryResponse,
  ParkingHistoryResponse,
  AuditLogResponse,
} from '../types';

export const reportApi = {
  getSummary: async (): Promise<FacilitySummaryResponse> => {
    const res = await apiClient.get<FacilitySummaryResponse>('/reports/summary');
    return res.data;
  },

  getHistory: async (): Promise<ParkingHistoryResponse[]> => {
    const res = await apiClient.get<ParkingHistoryResponse[]>('/reports/parking-history');
    return res.data;
  },

  getStaffActivity: async (): Promise<AuditLogResponse[]> => {
    const res = await apiClient.get<AuditLogResponse[]>('/reports/staff-activity');
    return res.data;
  },
};
