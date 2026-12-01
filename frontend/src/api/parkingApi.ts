import { apiClient } from './client';
import type {
  ParkingArea,
  CreateParkingAreaRequest,
  UpdateParkingAreaRequest,
  ParkingSlot,
  CreateParkingSlotRequest,
  GenerateSlotsRequest,
  BatchCreateSlotsResponse,
  SlotStatusHistory,
  ParkingSlotStatus,
  ParkingFeature,
  ParkingFeatureRequest,
} from '../types';

export const parkingApi = {
  // Areas
  listAreas: async (): Promise<ParkingArea[]> => {
    const res = await apiClient.get<ParkingArea[]>('/parking-areas');
    return res.data;
  },

  createArea: async (data: CreateParkingAreaRequest): Promise<ParkingArea> => {
    const res = await apiClient.post<ParkingArea>('/parking-areas', data);
    return res.data;
  },

  updateArea: async (areaId: string, data: UpdateParkingAreaRequest): Promise<ParkingArea> => {
    const res = await apiClient.put<ParkingArea>(`/parking-areas/${areaId}`, data);
    return res.data;
  },

  deactivateArea: async (areaId: string): Promise<ParkingArea> => {
    const res = await apiClient.post<ParkingArea>(`/parking-areas/${areaId}/deactivate`);
    return res.data;
  },

  activateArea: async (areaId: string): Promise<ParkingArea> => {
    const res = await apiClient.post<ParkingArea>(`/parking-areas/${areaId}/activate`);
    return res.data;
  },

  deleteArea: async (areaId: string): Promise<{ message: string }> => {
    const res = await apiClient.delete<{ message: string }>(`/parking-areas/${areaId}`);
    return res.data;
  },

  // Slots
  listSlots: async (areaId?: string, status?: ParkingSlotStatus): Promise<ParkingSlot[]> => {
    const params: Record<string, string> = {};
    if (areaId) params.areaId = areaId;
    if (status) params.status = status;
    const res = await apiClient.get<ParkingSlot[]>('/slots', { params });
    return res.data;
  },

  createSlot: async (data: CreateParkingSlotRequest): Promise<ParkingSlot> => {
    const res = await apiClient.post<ParkingSlot>('/slots', data);
    return res.data;
  },

  generateSlots: async (data: GenerateSlotsRequest): Promise<BatchCreateSlotsResponse> => {
    const res = await apiClient.post<BatchCreateSlotsResponse>('/slots/generate', data);
    return res.data;
  },

  updateSlotStatus: async (slotId: string, status: ParkingSlotStatus, reason?: string): Promise<ParkingSlot> => {
    const res = await apiClient.put<ParkingSlot>(`/slots/${slotId}`, { status, reason });
    return res.data;
  },

  getSlotHistory: async (slotId: string): Promise<SlotStatusHistory[]> => {
    const res = await apiClient.get<SlotStatusHistory[]>(`/slots/${slotId}/history`);
    return res.data;
  },

  // Features
  listFeatures: async (): Promise<ParkingFeature[]> => {
    const res = await apiClient.get<ParkingFeature[]>('/parking-features');
    return res.data;
  },

  createFeature: async (data: ParkingFeatureRequest): Promise<ParkingFeature> =>
    (await apiClient.post<ParkingFeature>('/parking-features', data)).data,

  updateFeature: async (featureId: string, data: ParkingFeatureRequest): Promise<ParkingFeature> =>
    (await apiClient.put<ParkingFeature>(`/parking-features/${featureId}`, data)).data,

  deleteFeature: async (featureId: string): Promise<{ message: string }> =>
    (await apiClient.delete<{ message: string }>(`/parking-features/${featureId}`)).data,
};
