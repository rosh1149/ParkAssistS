export type UserRole = 'ADMIN' | 'STAFF_ENTRY' | 'STAFF_EXIT';

export type VehicleCategory = 'TWO_WHEELER' | 'FOUR_WHEELER' | 'COMMERCIAL';

export type RequirementPreference = 'ANY' | 'LOWEST_PRICE' | 'FEATURE';

export type ParkingAreaType = 'SLOT_BASED' | 'CAPACITY_BASED';

export type ParkingAreaStatus = 'AVAILABLE' | 'FULL' | 'BLOCKED';

export type ParkingSlotStatus = 'AVAILABLE' | 'HELD' | 'OCCUPIED' | 'BLOCKED';

export type ParkingSessionStatus = 'ACTIVE' | 'COMPLETED' | 'CANCELLED';

export type AssignmentStatus = 'HELD' | 'CONSUMED' | 'EXPIRED';

export type PricingModel = 'FLAT' | 'HOURLY' | 'DAILY' | 'SLAB';

export type PaymentTiming = 'PAY_AT_ENTRY' | 'PAY_AT_EXIT';

export type PaymentMethod = 'CASH' | 'UPI' | 'CARD' | 'OTHER';

export type PaymentStatus = 'COMPLETED' | 'FAILED' | 'REFUNDED';

export type AuditActionType =
  | 'FACILITY_CREATED'
  | 'FACILITY_UPDATED'
  | 'PARKING_AREA_CREATED'
  | 'PARKING_AREA_UPDATED'
  | 'PARKING_SLOT_CREATED'
  | 'PARKING_SLOT_UPDATED'
  | 'PARKING_FEATURE_CREATED'
  | 'PRICING_RULE_CREATED'
  | 'PRICING_RULE_UPDATED'
  | 'STAFF_CREATED'
  | 'STAFF_UPDATED'
  | 'ALLOCATION_REQUESTED'
  | 'PARKING_ASSIGNED'
  | 'MANUAL_OVERRIDE'
  | 'ASSIGNMENT_EXPIRED'
  | 'ENTRY_COMPLETED'
  | 'PAYMENT_RECORDED'
  | 'EXIT_COMPLETED';

// Auth Types
export interface AuthenticatedUser {
  userId: string;
  role: UserRole;
  facilityId: string;
}

export interface LoginResponse {
  token: string;
  user: {
    id: string;
    role: UserRole;
    facilityId: string;
  };
}

export interface OnboardingRequest {
  facilityName: string;
  facilityType: 'MALL' | 'PRIVATE' | 'COMMERCIAL' | 'OTHER';
  address: string;
  holdTimeoutSeconds?: number;
  adminName: string;
  username: string;
  password: string;
}

export interface OnboardingResponse {
  facilityId: string;
  adminUserId: string;
  facilityName: string;
  username: string;
}

export interface StaffMember {
  id: string;
  username: string;
  name: string;
  role: UserRole;
  shiftZone: string | null;
  active: boolean;
  createdAt: string;
}

export interface CreateStaffRequest {
  name: string;
  username: string;
  password: string;
  role: UserRole;
  shiftZone?: string;
}

export interface UpdateStaffRequest {
  name: string;
  shiftZone?: string;
  active: boolean;
}

// Facility Types
export interface Facility {
  id: string;
  name: string;
  facilityType: 'MALL' | 'PRIVATE' | 'COMMERCIAL' | 'OTHER';
  address: string;
  holdTimeoutSeconds: number;
}

export interface UpdateFacilityRequest {
  name: string;
  facilityType: 'MALL' | 'PRIVATE' | 'COMMERCIAL' | 'OTHER';
  address: string;
  holdTimeoutSeconds: number;
}

// Parking Area & Slot Types
export interface ParkingArea {
  id: string;
  name: string;
  areaType: ParkingAreaType;
  maxCapacity: number | null;
  currentOccupancy: number;
  availableCapacity: number | null;
  status: ParkingAreaStatus;
  supportsEv: boolean;
  features: string[];
  utilizationPercentage?: number;
  totalSpaces?: number;
  occupiedSpaces?: number;
  heldSpaces?: number;
  blockedSpaces?: number;
  availableSpaces?: number;
}

export interface CreateParkingAreaRequest {
  name: string;
  areaType: ParkingAreaType;
  maxCapacity?: number;
  supportsEv: boolean;
  supportedCategories: VehicleCategory[];
  featureIds?: string[];
  status?: ParkingAreaStatus;
}

export interface UpdateParkingAreaRequest {
  name: string;
  areaType: ParkingAreaType;
  maxCapacity?: number;
  supportsEv: boolean;
  supportedCategories: VehicleCategory[];
  featureIds?: string[];
  status?: ParkingAreaStatus;
}

export interface ParkingSlot {
  id: string;
  areaId: string;
  slotNumber: string;
  status: ParkingSlotStatus;
  heldUntil: string | null;
  supportsEv: boolean;
  features: string[];
  blockedReason?: string | null;
}

export interface CreateParkingSlotRequest {
  areaId: string;
  slotNumber: string;
  supportsEv: boolean;
  supportedCategories: VehicleCategory[];
  featureIds?: string[];
}

export interface GenerateSlotsRequest {
  areaId: string;
  prefix: string;
  count: number;
  startNumber: number;
  supportsEv: boolean;
  supportedCategories: VehicleCategory[];
  featureIds?: string[];
}

export interface BatchCreateSlotsResponse {
  createdCount: number;
  slots: ParkingSlot[];
}

export interface SlotStatusHistory {
  id: string;
  slotId: string;
  previousStatus: ParkingSlotStatus | null;
  newStatus: ParkingSlotStatus;
  reason: string | null;
  changedByUsername: string;
  changedAt: string;
}

export interface ParkingFeature {
  id: string;
  featureName: string;
}

// Pricing Types
export interface PricingSlab {
  minDurationMinutes: number;
  maxDurationMinutes?: number | null;
  amount: number;
}

export interface PricingRule {
  id: string;
  areaId: string | null;
  vehicleCategory: VehicleCategory;
  supportsEv: boolean;
  pricingModel: PricingModel;
  baseRate: number;
  hourlyRate: number;
  paymentTiming: PaymentTiming;
  active: boolean;
}

export interface CreatePricingRuleRequest {
  areaId?: string | null;
  vehicleCategory: VehicleCategory;
  supportsEv: boolean;
  pricingModel: PricingModel;
  baseRate: number;
  hourlyRate: number;
  paymentTiming: PaymentTiming;
  slabs?: PricingSlab[];
}

// Entry & Allocation Types
export interface Vehicle {
  id: string;
  category: VehicleCategory;
  electric: boolean;
  licensePlate: string;
}

export interface CreateVehicleRequest {
  vehicleCategory: VehicleCategory;
  electric: boolean;
  licensePlate?: string;
}

export interface AllocationCandidate {
  areaId: string;
  slotId: string | null;
  areaName: string;
  slotNumber: string | null;
  estimatedPrice: number | null;
  reason: string;
  paymentTiming?: PaymentTiming | null;
}

export interface AllocationRequest {
  vehicleCategory: VehicleCategory;
  electric: boolean;
  preference: RequirementPreference;
  requestedFeatureId?: string | null;
  expectedDurationMinutes?: number | null;
}

export interface AllocationResponse {
  recommendation: AllocationCandidate | null;
  alternatives: AllocationCandidate[];
  message: string;
}

export interface AssignParkingRequest {
  vehicleId: string;
  areaId: string;
  slotId?: string | null;
  recommendedAreaId?: string | null;
  recommendedSlotId?: string | null;
  preference: RequirementPreference;
  requestedFeatureId?: string | null;
}

export interface AssignmentResponse {
  assignmentId: string;
  status: AssignmentStatus;
  expiresAt: string;
  areaId: string;
  slotId: string | null;
}

export interface Ticket {
  id: string;
  ticketNumber: string;
  issuedAt: string;
}

export interface EntryResponse {
  sessionId: string;
  status: ParkingSessionStatus;
  entryTime: string;
  areaId: string;
  slotId: string | null;
  ticket: Ticket;
  paymentTiming?: PaymentTiming | null;
  entryFee?: number | null;
  payment?: PaymentResponse | null;
}

// Exit & Payment Types
export interface ActiveSessionResponse {
  sessionId: string;
  ticketNumber: string;
  licensePlate: string | null;
  entryTime: string;
  calculatedCharge: number;
  paymentTiming?: PaymentTiming | null;
  paymentId?: string | null;
  paymentStatus?: PaymentStatus | null;
  paymentMethod?: PaymentMethod | null;
  paidAmount?: number | null;
  balanceDue?: number | null;
  refundDue?: number | null;
  estimatedDurationMinutes?: number | null;
  actualDurationMinutes?: number | null;
}

export interface PaymentResponse {
  id: string;
  sessionId: string;
  amount: number;
  paymentStatus: PaymentStatus;
  paymentMethod: PaymentMethod;
  paymentTime: string;
}

export interface RecordPaymentRequest {
  sessionId: string;
  paymentMethod: PaymentMethod;
}

export interface ExitRequest {
  paymentId?: string | null;
  paymentMethod?: PaymentMethod | null;
}

export interface ExitResponse {
  sessionId: string;
  status: ParkingSessionStatus;
  exitTime: string;
  amountPaid: number;
  refundAmount?: number | null;
  totalActualCharge?: number | null;
}

// Reporting & Audit Types
export interface FacilitySummaryResponse {
  configuredCapacity: number;
  occupiedCapacity: number;
  availableCapacity: number;
  heldSlots: number;
  blockedSlots: number;
  entriesToday: number;
  exitsToday: number;
  revenueToday: number;
  utilizationPercentage?: number;
}

export interface ParkingHistoryResponse {
  sessionId: string;
  ticketNumber: string;
  licensePlate: string | null;
  areaName: string;
  slotNumber: string | null;
  entryTime: string;
  exitTime: string | null;
  status: ParkingSessionStatus;
}

export interface AuditLogResponse {
  id: string;
  actorUserId: string | null;
  actorName: string;
  action: AuditActionType;
  timestamp: string;
  notes: string;
  originalSlotId: string | null;
  selectedSlotId: string | null;
}

export interface ApiError {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  details?: unknown;
}


