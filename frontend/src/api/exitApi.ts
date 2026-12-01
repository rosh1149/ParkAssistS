import { apiClient } from './client';
import type { ActiveSessionResponse, ExitRequest, ExitResponse } from '../types';

export const exitApi = {
  /** Accepts a ticket number or a vehicle registration number. */
  lookup: async (query: string): Promise<ActiveSessionResponse> =>
    (await apiClient.get<ActiveSessionResponse>('/tickets/lookup', { params: { query } })).data,

  completeExit: async (sessionId: string, data: ExitRequest): Promise<ExitResponse> =>
    (await apiClient.post<ExitResponse>(`/sessions/${sessionId}/exit`, data)).data,

  overrideExit: async (sessionId: string, reason: string): Promise<ExitResponse> =>
    (await apiClient.post<ExitResponse>(`/sessions/${sessionId}/override-exit`, { reason })).data,
};
