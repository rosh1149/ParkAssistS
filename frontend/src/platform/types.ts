import type { FacilityType, PaymentMethod, UserRole, VehicleCategory } from '../types';

export type FacilityStatus = 'ACTIVE' | 'SUSPENDED' | 'DEACTIVATED';
export type RegistrationStatus = 'PENDING' | 'APPROVED' | 'REJECTED';
export type RegistrationSource = 'LEGACY' | 'INITIAL_SETUP' | 'SUPER_ADMIN' | 'INVITATION';
export type AuditOutcome = 'SUCCESS' | 'FAILURE' | 'DENIED';
export type PlatformAuditAction =
  | 'SUPER_ADMIN_BOOTSTRAPPED' | 'LOGIN_SUCCEEDED' | 'LOGIN_FAILED' | 'LOGOUT' | 'PASSWORD_CHANGED'
  | 'FACILITY_REGISTERED' | 'FACILITY_UPDATED' | 'FACILITY_STATUS_CHANGED'
  | 'REGISTRATION_SUBMITTED' | 'REGISTRATION_APPROVED' | 'REGISTRATION_REJECTED'
  | 'INVITATION_CREATED' | 'INVITATION_REVOKED' | 'INVITATION_USE_DENIED'
  | 'FACILITY_ADMIN_CREATED' | 'FACILITY_ADMIN_ASSIGNMENTS_CHANGED' | 'FACILITY_ADMIN_STATUS_CHANGED'
  | 'FACILITY_SWITCHED' | 'PLATFORM_SETTINGS_UPDATED';

export interface PageResponse<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}

export interface PlatformUser {
  id: string;
  role: UserRole;
  facilityId: null;
  username: string;
  name: string;
  facilityName: null;
}

export interface PlatformLoginResponse {
  token: string | null;
  refreshToken: string | null;
  user: PlatformUser | null;
  mfaRequired: boolean;
  mfaToken: string | null;
  captchaRequired: boolean;
  captchaChallenge: { challengeId: string; question: string } | null;
}

export interface AdminRef {
  id: string;
  name: string;
  username: string;
  active: boolean;
}

export interface FacilitySummary {
  id: string;
  code: string | null;
  name: string;
  facilityType: FacilityType;
  city: string | null;
  state: string | null;
  status: FacilityStatus;
  registrationSource: RegistrationSource;
  createdAt: string;
  admins: AdminRef[];
  capacity: number;
  occupied: number;
  available: number;
  occupancyPercent: number;
  activeSessions: number;
}

export interface FacilityDetailsInput {
  name: string;
  facilityType: FacilityType;
  address: string;
  holdTimeoutSeconds: number | null;
  city: string | null;
  state: string | null;
  postalCode: string | null;
  contactPhone: string | null;
  contactEmail: string | null;
  totalCapacity: number | null;
  floors: number | null;
  operatingHours: string | null;
  description: string | null;
}

export interface NewAdminAccount {
  name: string;
  username: string;
  password: string;
}

export interface FacilityDetail {
  summary: FacilitySummary;
  address: string | null;
  postalCode: string | null;
  contactPhone: string | null;
  contactEmail: string | null;
  declaredCapacity: number | null;
  floorCount: number | null;
  operatingHours: string | null;
  description: string | null;
  holdTimeoutSeconds: number;
  statusReason: string | null;
  statusChangedAt: string | null;
  updatedAt: string | null;
  areas: { id: string; name: string; areaType: string; status: string; capacity: number; occupied: number; held: number; blocked: number; supportsEv: boolean; vehicleCategories: string[] }[];
  admins: AdminRef[];
  staff: { id: string; name: string; username: string; role: UserRole; shiftZone: string | null; active: boolean; lastLoginAt: string | null }[];
  pricing: { id: string; area: string; vehicleCategory: VehicleCategory; electric: boolean; model: string; baseRate: number; hourlyRate: number | null; paymentTiming: string; active: boolean }[];
  paymentMethods: { method: PaymentMethod; label: string; enabled: boolean; accountHolderName: string | null; bankName: string | null; accountNumberMasked: string | null; ifscCode: string | null; upiId: string | null }[];
  payments: { netRevenue30d: number; netRevenueAllTime: number; payments30d: number; byMethod30d: Record<string, number>; pendingVerification: number; pendingCount: number };
  recentSessions: { id: string; ticketNumber: string; licensePlate: string | null; vehicleCategory: VehicleCategory; location: string; entryTime: string; exitTime: string | null; status: string; charge: number | null }[];
  activity: ActivityItem[];
  registrationHistory: { id: string; status: RegistrationStatus; source: RegistrationSource; submittedAt: string; reviewedAt: string | null; reviewedBy: string | null; reviewNote: string | null }[];
}

export interface ActivityItem {
  at: string;
  actor: string | null;
  action: string;
  details: string | null;
  source: string;
}

export interface Registration {
  id: string;
  status: RegistrationStatus;
  source: RegistrationSource;
  facilityName: string;
  facilityType: FacilityType;
  address: string;
  city: string | null;
  state: string | null;
  postalCode: string | null;
  contactPhone: string | null;
  contactEmail: string | null;
  declaredCapacity: number | null;
  floorCount: number | null;
  operatingHours: string | null;
  description: string | null;
  holdTimeoutSeconds: number;
  adminName: string;
  adminUsername: string;
  submittedAt: string;
  invitationIntendedFor: string | null;
  reviewedAt: string | null;
  reviewedBy: string | null;
  reviewNote: string | null;
  facilityId: string | null;
  facilityCode: string | null;
}

export interface Invitation {
  id: string;
  code: string;
  facilityId: string | null;
  role: UserRole;
  expiresAt: string;
  createdBy: string | null;
  createdAt: string;
  maxUses: number;
  useCount: number;
  requiresApproval: boolean;
  intendedFor: string | null;
  status: 'ACTIVE' | 'EXPIRED' | 'REVOKED' | 'EXHAUSTED';
  lastUsedAt: string | null;
  lastUsedBy: string | null;
  revokedAt: string | null;
  revokedBy: string | null;
}

export interface AssignedFacility {
  id: string;
  code: string | null;
  name: string;
  status: FacilityStatus;
  home: boolean;
  assignedAt: string;
}

export interface FacilityAdmin {
  id: string;
  name: string;
  username: string;
  active: boolean;
  createdAt: string;
  lastLoginAt: string | null;
  mfaEnabled: boolean;
  facilities: AssignedFacility[];
}

export interface FacilityAdminDetail {
  admin: FacilityAdmin;
  activity: ActivityItem[];
}

export interface CountPoint {
  bucketStart: string;
  label: string;
  count: number;
}

export interface Overview {
  kpis: {
    totalFacilities: number; activeFacilities: number; pendingApprovals: number; suspendedFacilities: number;
    deactivatedFacilities: number; facilityAdmins: number; activeFacilityAdmins: number; parkingSlots: number;
    totalCapacity: number; occupied: number; available: number; activeSessions: number; totalRevenue: number; revenueLast30Days: number;
  };
  facilitiesByStatus: Record<string, number>;
  topFacilitiesByRevenue: { name: string; value: number }[];
  registrationsByMonth: CountPoint[];
  pendingRegistrations: Registration[];
  recentActivity: ActivityItem[];
  generatedAt: string;
}

export interface PlatformAnalytics {
  filters: { from: string; to: string; timezone: string; granularity: string; facilityIds: string[] };
  kpis: {
    netRevenue: number; grossRevenue: number; refunds: number; transactions: number; entries: number; exits: number;
    averageDurationMinutes: number; activeSessions: number; capacity: number; occupiedNow: number; occupancyNowPercent: number;
    averageUtilizationPercent: number; facilitiesInScope: number; newFacilities: number; pendingVerificationAmount: number;
  };
  series: { bucketStart: string; label: string; revenue: number; entries: number; exits: number; utilizationPercent: number | null }[];
  facilityComparison: {
    facilityId: string; code: string | null; name: string; city: string | null; status: FacilityStatus; revenue: number; entries: number;
    exits: number; averageDurationMinutes: number; capacity: number; occupiedNow: number; occupancyNowPercent: number; averageUtilizationPercent: number;
  }[];
  categoryMix: { category: VehicleCategory; entries: number }[];
  paymentMix: { method: PaymentMethod; count: number; amount: number }[];
  hourly: { hour: number; entries: number; exits: number }[];
  registrations: CountPoint[];
  facilitiesByStatus: Record<string, number>;
  generatedAt: string;
}

export interface AuditEntry {
  id: string;
  createdAt: string;
  actorUserId: string | null;
  actorUsername: string | null;
  actorRole: UserRole | null;
  action: PlatformAuditAction;
  entityType: string | null;
  entityId: string | null;
  facilityId: string | null;
  facilityName: string | null;
  outcome: AuditOutcome;
  details: string | null;
  ipAddress: string | null;
}

export interface PlatformSettings {
  invitationRegistrationEnabled: boolean;
  defaultInvitationExpiryHours: number;
  maxInvitationUses: number;
  supportEmail: string | null;
  superAdminBootstrappedAt: string | null;
  updatedAt: string | null;
}
