export type UserRole = 'SUPER_ADMIN' | 'ADMIN' | 'STAFF_ENTRY' | 'STAFF_EXIT';

export type FacilityType = 'MALL' | 'PRIVATE' | 'COMMERCIAL' | 'OTHER';

export type VehicleCategory = 'TWO_WHEELER' | 'FOUR_WHEELER' | 'COMMERCIAL';

export type RequirementPreference = 'ANY' | 'LOWEST_PRICE' | 'FEATURE';

export type ParkingAreaType = 'SLOT_BASED' | 'CAPACITY_BASED';

export type ParkingAreaStatus = 'AVAILABLE' | 'FULL' | 'BLOCKED';

export type ParkingSlotStatus = 'AVAILABLE' | 'HELD' | 'OCCUPIED' | 'BLOCKED';

export type ParkingSessionStatus = 'ACTIVE' | 'COMPLETED' | 'CANCELLED';

export type AssignmentStatus = 'HELD' | 'CONSUMED' | 'EXPIRED';

export type PricingModel = 'FLAT' | 'HOURLY' | 'DAILY' | 'SLAB';

export type PaymentTiming = 'PAY_AT_ENTRY' | 'PAY_AT_EXIT';

export type PaymentMethod = 'CASH' | 'UPI' | 'CARD' | 'OTHER' | 'BANK_TRANSFER';

export type PaymentStatus = 'PENDING' | 'COMPLETED' | 'FAILED' | 'REFUNDED';

export type AuditActionType =
  | 'ENTRY_CREATED'
  | 'ENTRY_DENIED'
  | 'TICKET_ISSUED'
  | 'MANUAL_OVERRIDE'
  | 'STATUS_CHANGED'
  | 'PAYMENT_RECORDED'
  | 'EXIT_COMPLETED'
  | 'SLOT_BLOCKED'
  | 'ADMIN_BOOTSTRAPPED'
  | 'PAYMENT_PENDING'
  | 'PAYMENT_VERIFIED'
  | 'PAYMENT_REJECTED'
  | 'EXIT_OVERRIDE'
  | 'EXIT_DENIED'
  | 'PAYMENT_CONFIG_UPDATED'
  | 'FEATURE_CREATED'
  | 'FEATURE_UPDATED'
  | 'FEATURE_DELETED';

// Auth Types
export interface AuthenticatedUser {
  id: string;
  role: UserRole;
  facilityId: string | null;
  username: string | null;
  name: string | null;
  facilityName: string | null;
}

export interface LoginResponse {
  token: string | null;
  refreshToken: string | null;
  user: AuthenticatedUser | null;
  mfaRequired: boolean;
  mfaToken: string | null;
  captchaRequired: boolean;
  captchaChallenge: { challengeId: string; question: string } | null;
}

export interface MyFacility {
  id: string;
  code: string | null;
  name: string;
  city: string | null;
  status: 'ACTIVE' | 'SUSPENDED' | 'DEACTIVATED';
  home: boolean;
  current: boolean;
}

export interface OnboardingRequest {
  facilityName: string;
  facilityType: 'MALL' | 'PRIVATE' | 'COMMERCIAL' | 'OTHER';
  address: string;
  holdTimeoutSeconds?: number;
  city?: string | null;
  state?: string | null;
  postalCode?: string | null;
  contactPhone?: string | null;
  contactEmail?: string | null;
  totalCapacity?: number | null;
  floors?: number | null;
  operatingHours?: string | null;
  description?: string | null;
  adminName: string;
  username: string;
  password: string;
  confirmPassword?: string;
  invitationCode?: string;
}

export interface OnboardingResponse {
  facilityId: string | null;
  adminUserId: string | null;
  facilityName: string;
  username: string;
  status: 'ACTIVE' | 'PENDING_APPROVAL' | string;
  requestId: string | null;
  message: string | null;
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

export type FeatureCategory =
  | 'EV_CHARGING'
  | 'ACCESSIBLE_PARKING'
  | 'COVERED_PARKING'
  | 'SECURITY_CAMERA'
  | 'ELEVATOR'
  | 'RESTROOM'
  | 'CAR_WASH'
  | 'VALET'
  | 'OTHER';

export type FeatureStatus = 'ACTIVE' | 'MAINTENANCE' | 'INACTIVE';

export type FeatureLocationStatus = 'AVAILABLE' | 'IN_USE' | 'OUT_OF_SERVICE';

export type AttributeValue = string | number | boolean;

export interface FeatureLocation {
  id: string;
  identifier: string | null;
  areaId: string | null;
  areaName: string | null;
  floorLevel: string | null;
  zone: string | null;
  slotReference: string | null;
  description: string | null;
  status: FeatureLocationStatus;
  attributes: Record<string, AttributeValue>;
  position: string;
}

export interface ParkingFeature {
  id: string;
  featureName: string;
  category: FeatureCategory;
  description: string | null;
  status: FeatureStatus;
  attributes: Record<string, AttributeValue>;
  locations: FeatureLocation[];
  availableLocations: number;
  updatedAt: string | null;
}

export interface FeatureLocationRequest {
  identifier?: string | null;
  areaId?: string | null;
  floorLevel?: string | null;
  zone?: string | null;
  slotReference?: string | null;
  description?: string | null;
  status?: FeatureLocationStatus;
  attributes?: Record<string, AttributeValue>;
}

export interface ParkingFeatureRequest {
  featureName: string;
  category: FeatureCategory;
  description?: string | null;
  status: FeatureStatus;
  attributes?: Record<string, AttributeValue>;
  locations: FeatureLocationRequest[];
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
  licensePlate: string;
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
  paymentTiming: PaymentTiming;
  entryFee: number | null;
  payment: PaymentResponse | null;
  facilityName: string;
  areaName: string;
  slotNumber: string | null;
  licensePlate: string;
  vehicleCategory: VehicleCategory;
  electric: boolean;
  tariff: string;
  requestedFeature: string | null;
  featureLocations: string[];
}

// Exit & Payment Types
export interface ActiveSessionResponse {
  sessionId: string;
  ticketNumber: string;
  licensePlate: string | null;
  entryTime: string;
  calculatedCharge: number;
  paymentTiming: PaymentTiming;
  paymentId: string | null;
  paymentStatus: PaymentStatus | null;
  paymentMethod: PaymentMethod | null;
  paidAmount: number;
  balanceDue: number;
  refundDue: number;
  estimatedDurationMinutes: number | null;
  actualDurationMinutes: number;
  status: ParkingSessionStatus;
  vehicleCategory: VehicleCategory;
  electric: boolean;
  areaName: string;
  slotNumber: string | null;
  serverTime: string;
  pendingAmount: number;
  outstandingAmount: number;
  exitAllowed: boolean;
  exitBlockedReason: string | null;
  tariff: string;
  payments: PaymentResponse[];
}

export interface PaymentResponse {
  id: string;
  sessionId: string;
  amount: number;
  paymentStatus: PaymentStatus;
  paymentMethod: PaymentMethod;
  paymentTime: string;
  transactionReference: string | null;
  recordedBy: string | null;
  verifiedBy: string | null;
  verifiedAt: string | null;
  verificationNote: string | null;
  ticketNumber: string | null;
  licensePlate: string | null;
}

export interface RecordPaymentRequest {
  sessionId: string;
  paymentMethod: PaymentMethod;
  transactionReference?: string | null;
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
  refundAmount: number;
  totalActualCharge: number;
  ticketNumber: string;
  licensePlate: string;
  entryTime: string;
  durationMinutes: number;
  waivedAmount: number;
  overridden: boolean;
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



// Payment configuration
export interface PaymentSetting {
  method: PaymentMethod;
  enabled: boolean;
  configured: boolean;
  displayLabel: string;
  instructions: string | null;
  accountHolderName: string | null;
  accountNumber: string | null;
  accountNumberMasked: string | null;
  accountNumberUnreadable: boolean;
  bankName: string | null;
  ifscCode: string | null;
  branchName: string | null;
  upiId: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
}

export interface PaymentSettingRequest {
  enabled: boolean;
  displayLabel?: string | null;
  instructions?: string | null;
  accountHolderName?: string | null;
  accountNumber?: string | null;
  bankName?: string | null;
  ifscCode?: string | null;
  branchName?: string | null;
  upiId?: string | null;
}

export interface PayeeDetails {
  accountHolderName: string | null;
  bankName: string | null;
  accountNumber: string | null;
  ifscCode: string | null;
  branchName: string | null;
  upiId: string | null;
}

export interface AvailablePaymentMethod {
  method: PaymentMethod;
  label: string;
  instructions: string | null;
  requiresVerification: boolean;
  payee: PayeeDetails | null;
}

// Analytics
export type Granularity = 'AUTO' | 'DAY' | 'WEEK' | 'MONTH';

export interface AnalyticsKpis {
  grossRevenue: number;
  refunds: number;
  netRevenue: number;
  transactions: number;
  entries: number;
  exits: number;
  averageDurationMinutes: number;
  averageRevenuePerExit: number;
  activeNow: number;
  capacity: number;
  occupiedNow: number;
  occupancyNowPercent: number;
  pendingVerificationAmount: number;
  pendingVerificationCount: number;
  waivedAmount: number;
  overrideExits: number;
  peakHour: number | null;
  previousNetRevenue: number;
  previousEntries: number;
}

export interface AnalyticsResponse {
  filters: {
    from: string;
    to: string;
    timezone: string;
    granularity: Exclude<Granularity, 'AUTO'>;
    vehicleCategory: VehicleCategory | null;
    areaId: string | null;
    paymentMethod: PaymentMethod | null;
  };
  kpis: AnalyticsKpis;
  series: { bucketStart: string; label: string; revenue: number; transactions: number; entries: number; exits: number }[];
  occupancyByArea: { areaId: string; areaName: string; capacity: number; occupied: number; held: number; blocked: number; available: number; utilization: number; status: ParkingAreaStatus }[];
  categoryMix: { category: VehicleCategory; entries: number; revenue: number }[];
  paymentMix: { method: PaymentMethod; count: number; amount: number }[];
  hourly: { hour: number; entries: number; exits: number; averageOccupancy: number }[];
  heatmap: { dayOfWeek: number; hour: number; entries: number }[];
  areaPerformance: { areaId: string; areaName: string; sessions: number; revenue: number; averageDurationMinutes: number; utilizationNow: number }[];
  durationDistribution: { label: string; sessions: number }[];
  generatedAt: string;
}

export interface AnalyticsQuery {
  from: string;
  to: string;
  tz: string;
  granularity: Granularity;
  vehicleCategory?: VehicleCategory | '';
  areaId?: string;
  paymentMethod?: PaymentMethod | '';
}

export interface SessionReportRow {
  sessionId: string;
  ticketNumber: string;
  licensePlate: string | null;
  vehicleCategory: VehicleCategory;
  electric: boolean;
  areaName: string;
  slotNumber: string | null;
  entryTime: string;
  exitTime: string | null;
  durationMinutes: number;
  status: ParkingSessionStatus;
  charge: number | null;
  paid: number;
  waived: number | null;
  paymentMethods: string;
  overridden: boolean;
}

export interface SessionReportResponse {
  items: SessionReportRow[];
  total: number;
  page: number;
  size: number;
}

export interface LiveAvailabilityResponse {
  facilitySummary: FacilitySummaryResponse;
  areas: ParkingArea[];
  timestamp: string;
}
