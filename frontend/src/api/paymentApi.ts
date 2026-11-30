import { apiClient } from './client';
import type {
  AvailablePaymentMethod,
  PaymentMethod,
  PaymentResponse,
  PaymentSetting,
  PaymentSettingRequest,
  RecordPaymentRequest,
} from '../types';

export const paymentApi = {
  listSettings: async (): Promise<PaymentSetting[]> => (await apiClient.get<PaymentSetting[]>('/payment-settings')).data,

  updateSetting: async (method: PaymentMethod, data: PaymentSettingRequest): Promise<PaymentSetting> =>
    (await apiClient.put<PaymentSetting>(`/payment-settings/${method}`, data)).data,

  available: async (): Promise<AvailablePaymentMethod[]> =>
    (await apiClient.get<AvailablePaymentMethod[]>('/payment-settings/available')).data,

  record: async (data: RecordPaymentRequest): Promise<PaymentResponse> =>
    (await apiClient.post<PaymentResponse>('/payments', data)).data,

  pending: async (): Promise<PaymentResponse[]> => (await apiClient.get<PaymentResponse[]>('/payments/pending')).data,

  verify: async (paymentId: string, approved: boolean, note?: string): Promise<PaymentResponse> =>
    (await apiClient.post<PaymentResponse>(`/payments/${paymentId}/verify`, { approved, note })).data,
};
