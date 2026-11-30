import { apiClient } from './client';
import type {
  ActiveSessionResponse,
  PaymentResponse,
  RecordPaymentRequest,
  ExitRequest,
  ExitResponse,
} from '../types';

export const exitApi = {
  getTicket: async (ticketNumber: string): Promise<ActiveSessionResponse> => {
    const res = await apiClient.get<ActiveSessionResponse>(`/tickets/${encodeURIComponent(ticketNumber)}`);
    return res.data;
  },

  searchByLicensePlate: async (licensePlate: string): Promise<ActiveSessionResponse> => {
    const res = await apiClient.get<ActiveSessionResponse>('/tickets/search', {
      params: { licensePlate },
    });
    return res.data;
  },

  recordPayment: async (data: RecordPaymentRequest): Promise<PaymentResponse> => {
    const res = await apiClient.post<PaymentResponse>('/payments', data);
    return res.data;
  },

  completeExit: async (sessionId: string, data: ExitRequest): Promise<ExitResponse> => {
    const res = await apiClient.post<ExitResponse>(`/sessions/${sessionId}/exit`, data);
    return res.data;
  },
};
