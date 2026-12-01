import { apiClient } from './client';
import type {
  Vehicle,
  CreateVehicleRequest,
  AllocationRequest,
  AllocationResponse,
  AssignParkingRequest,
  AssignmentResponse,
  EntryResponse,
  PaymentMethod,
} from '../types';

export const entryApi = {
  createVehicle: async (data: CreateVehicleRequest): Promise<Vehicle> =>
    (await apiClient.post<Vehicle>('/vehicles', data)).data,

  getRecommendation: async (data: AllocationRequest): Promise<AllocationResponse> =>
    (await apiClient.post<AllocationResponse>('/parking/recommend', data)).data,

  assignParking: async (data: AssignParkingRequest): Promise<AssignmentResponse> =>
    (await apiClient.post<AssignmentResponse>('/parking/assign', data)).data,

  /** Entry time is assigned by the server; no time or duration is sent. */
  createSession: async (assignmentId: string, paymentMethod?: PaymentMethod | null, transactionReference?: string | null): Promise<EntryResponse> =>
    (await apiClient.post<EntryResponse>('/sessions', { assignmentId, paymentMethod: paymentMethod ?? null, transactionReference: transactionReference ?? null })).data,

  getAssignmentStatus: async (assignmentId: string): Promise<AssignmentResponse> =>
    (await apiClient.post<AssignmentResponse>(`/parking/assignments/${assignmentId}/status`)).data,
};
