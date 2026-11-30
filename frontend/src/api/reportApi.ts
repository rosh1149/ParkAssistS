import { apiClient } from './client';
import type {
  AnalyticsQuery,
  AnalyticsResponse,
  AuditLogResponse,
  FacilitySummaryResponse,
  LiveAvailabilityResponse,
  ParkingHistoryResponse,
  ParkingSessionStatus,
  SessionReportResponse,
} from '../types';

const clean = (params: Record<string, unknown>) =>
  Object.fromEntries(Object.entries(params).filter(([, value]) => value !== '' && value !== undefined && value !== null));

export const reportApi = {
  getSummary: async (): Promise<FacilitySummaryResponse> =>
    (await apiClient.get<FacilitySummaryResponse>('/reports/summary')).data,

  getHistory: async (): Promise<ParkingHistoryResponse[]> =>
    (await apiClient.get<ParkingHistoryResponse[]>('/reports/parking-history')).data,

  getStaffActivity: async (): Promise<AuditLogResponse[]> =>
    (await apiClient.get<AuditLogResponse[]>('/reports/staff-activity')).data,

  getAnalytics: async (query: AnalyticsQuery, signal?: AbortSignal): Promise<AnalyticsResponse> =>
    (await apiClient.get<AnalyticsResponse>('/reports/analytics', { params: clean({ ...query }), signal })).data,

  getSessions: async (
    query: AnalyticsQuery & { status?: ParkingSessionStatus | ''; search?: string; page?: number; size?: number },
    signal?: AbortSignal,
  ): Promise<SessionReportResponse> =>
    (await apiClient.get<SessionReportResponse>('/reports/sessions', {
      params: clean({ ...query, granularity: undefined, paymentMethod: undefined }),
      signal,
    })).data,

  getLiveAvailability: async (): Promise<LiveAvailabilityResponse> =>
    (await apiClient.get<LiveAvailabilityResponse>('/availability')).data,
};
