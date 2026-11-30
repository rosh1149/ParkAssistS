import { apiClient } from './client';
import type {
  Vehicle,
  CreateVehicleRequest,
  AllocationRequest,
  AllocationResponse,
  AssignParkingRequest,
  AssignmentResponse,
  EntryResponse,
  RecordPaymentRequest,
  PaymentResponse,
  PaymentMethod,
} from '../types';

export const entryApi = {
  createVehicle: async (data: CreateVehicleRequest): Promise<Vehicle> => {
    const res = await apiClient.post<Vehicle>('/vehicles', data);
    return res.data;
  },

  getRecommendation: async (data: AllocationRequest): Promise<AllocationResponse> => {
    const res = await apiClient.post<AllocationResponse>('/parking/recommend', data);
    return res.data;
  },

  assignParking: async (data: AssignParkingRequest): Promise<AssignmentResponse> => {
    const res = await apiClient.post<AssignmentResponse>('/parking/assign', data);
    return res.data;
  },

  createSession: async (assignmentId: string, paymentMethod?: PaymentMethod, expectedDurationMinutes?: number): Promise<EntryResponse> => {
    const res = await apiClient.post<EntryResponse>('/sessions', { assignmentId, paymentMethod, expectedDurationMinutes });
    return res.data;
  },

  recordPayment: async (data: RecordPaymentRequest): Promise<PaymentResponse> => {
    const res = await apiClient.post<PaymentResponse>('/payments', data);
    return res.data;
  },

  getAssignmentStatus: async (assignmentId: string): Promise<AssignmentResponse> => {
    const res = await apiClient.post<AssignmentResponse>(`/parking/assignments/${assignmentId}/status`);
    return res.data;
  },
};
