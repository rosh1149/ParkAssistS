# ParkAssist: API Specification

**Note on Security & Isolation:**
Operational endpoints require a valid JWT bearer token. The backend extracts `facilityId`, `userId`, and `role` from the token to enforce facility isolation and permissions. Clients do not pass `facility_id` in request bodies. Public endpoints are `POST /auth/onboarding` and `POST /auth/login`.

## Implemented REST Contract

The original endpoint inventory below is retained for project history. The concrete backend currently uses the following DTO contract; request and response JSON uses camelCase.

| Endpoint | Method | Caller | Behavior |
| :--- | :--- | :--- | :--- |
| `/auth/onboarding` | POST | Public | Creates the first Facility and ADMIN in one transaction. |
| `/auth/login` | POST | Public | Accepts `username` and `password`; returns bearer JWT and user ID, role, and facility ID. |
| `/auth/me` | GET | Any authenticated role | Returns authenticated user ID, role, and facility ID. |
| `/facilities/me` | GET / PUT | Any role / ADMIN | Read or update only the caller's facility. |
| `/parking-areas` | GET / POST | All roles / ADMIN | Facility-scoped list/create. |
| `/parking-areas/{areaId}` | PUT | ADMIN | Update area configuration; status may be AVAILABLE or BLOCKED (`FULL` is derived). |
| `/slots` | GET / POST | All roles / ADMIN | Facility-scoped list/create. |
| `/slots/{slotId}` | PUT | ADMIN | Set AVAILABLE or BLOCKED; audited. |
| `/parking-features` | GET / POST | All roles / ADMIN | Facility-scoped feature management. |
| `/staff` and `/staff/{userId}` | GET / POST / PUT | ADMIN | Facility-scoped staff management; never returns password hashes. |
| `/pricing-rules` | GET / POST / PUT | ADMIN | Manage facility- or area-scoped rules and slabs; PUT updates a rule without changing its scope or vehicle category. |
| `/vehicles` | POST | STAFF_ENTRY | Record visit vehicle data for the authenticated facility. |
| `/parking/recommend` | POST | STAFF_ENTRY | Return a deterministic recommendation and compatible alternatives. |
| `/parking/assign` | POST | STAFF_ENTRY | Lock and hold a valid location; manual changes are audited. |
| `/sessions` | POST | STAFF_ENTRY | Consume an unexpired assignment, issue ticket, and create active session. |
| `/tickets/{ticketNumber}` | GET | STAFF_EXIT | Find active session and calculate current charge. |
| `/tickets/search?licensePlate=...` | GET | STAFF_EXIT | Facility-scoped fallback lookup by vehicle number. |
| `/payments` | POST | STAFF_ENTRY | Record a server-calculated PAY_AT_ENTRY payment. |
| `/sessions/{sessionId}/exit` | POST | STAFF_EXIT | Complete checkout. PAY_AT_EXIT sends `paymentMethod`; PAY_AT_ENTRY sends `paymentId`. |
| `/reports/summary` | GET | ADMIN | Occupancy, availability, blocked/held slots, today's entries/exits, and revenue. |
| `/reports/parking-history` | GET | ADMIN | Facility-scoped session history. |
| `/reports/staff-activity` | GET | ADMIN | Facility-scoped immutable audit records. |

Authentication uses the existing `username` identity rather than the legacy table's `email` examples. Entities are not serialized directly. Error bodies use `timestamp`, `status`, `code`, and `message`.

---

## 1. AUTH

| Endpoint | Method | Caller | Request Payload (In) | Response (Out) |
| :--- | :--- | :--- | :--- | :--- |
| `/auth/login` | POST | Admin, Staff | `{ "email": "str", "password": "str" }` | `{ "token": "jwt", "user": { "id": "uuid", "role": "enum", "facility_id": "uuid" } }` |
| `/auth/logout` | POST | Admin, Staff | `null` | `{ "message": "Logged out successfully" }` |

---

## 2. FACILITY & CONFIGURATION

| Endpoint | Method | Caller | Request Payload (In) | Response (Out) |
| :--- | :--- | :--- | :--- | :--- |
| `/facilities` | POST | System Admin | `{ "name": "str", "address": "str", "hold_timeout_seconds": "int" }` | `Facility` object |
| `/facilities/me` | GET | Admin, Staff | `null` | `Facility` object (derived from token) |
| `/facilities/me` | PUT | Admin | `{ "name": "str", "address": "str", "hold_timeout_seconds": "int" }` | Updated `Facility` object |

---

## 3. PARKING AREAS & SLOTS

| Endpoint | Method | Caller | Request Payload (In) | Response (Out) |
| :--- | :--- | :--- | :--- | :--- |
| `/parking-areas` | POST | Admin | `{ "name": "str", "area_type": "enum", "max_capacity": "int" }` | `ParkingArea` object |
| `/parking-areas` | GET | Admin, Staff | `?status=AVAILABLE` (optional filter) | List of `ParkingArea` objects |
| `/parking-areas/{id}` | PUT | Admin | `{ "name": "str", "max_capacity": "int", "status": "enum" }` | Updated `ParkingArea` object |
| `/slots` | POST | Admin | `{ "area_id": "uuid", "slot_number": "str", "feature_ids": ["uuid"] }` | `ParkingSlot` object |
| `/slots` | GET | Admin, Staff | `?area_id=uuid & status=AVAILABLE` | List of `ParkingSlot` objects |
| `/slots/{id}` | PUT | Admin | `{ "status": "enum" }` | Updated `ParkingSlot` object |

---

## 4. STAFF MANAGEMENT

| Endpoint | Method | Caller | Request Payload (In) | Response (Out) |
| :--- | :--- | :--- | :--- | :--- |
| `/staff` | POST | Admin | `{ "name": "str", "email": "str", "password": "str", "role": "enum", "shift_zone": "str" }` | `User` object (Staff) |
| `/staff` | GET | Admin | `?is_active=true` | List of `User` objects |
| `/staff/{id}` | PUT | Admin | `{ "name": "str", "shift_zone": "str", "is_active": "bool" }` | Updated `User` object |

---

## 5. CORE WORKFLOW: ENTRY (ALLOCATION & SESSION)

| Endpoint | Method | Caller | Request Payload (In) | Response (Out) |
| :--- | :--- | :--- | :--- | :--- |
| `/vehicles` | POST | Staff_Entry | `{ "vehicle_type": "enum", "license_plate": "str" (optional) }` | `Vehicle` object |
| `/parking/recommend` | POST | Staff_Entry | `{ "vehicle_type": "enum", "required_features": ["uuid"] }` | `{ "recommended_slot_id": "uuid", "recommended_area_id": "uuid" }` <br> **OR** <br> `{ "error": "NO_SUITABLE_SLOT", "alternatives": [...] }` |
| `/parking/assign` | POST | Staff_Entry | `{ "vehicle_id": "uuid", "recommended_slot_id": "uuid", "override_slot_id": "uuid" (optional) }` | `{ "assignment_id": "uuid", "status": "HELD", "expires_at": "timestamp" }` <br> *(Automatically creates AuditLog if overridden)* |
| `/sessions` | POST | Staff_Entry | `{ "assignment_id": "uuid", "vehicle_id": "uuid" }` | `{ "session": ParkingSession, "ticket": Ticket }` <br> *(Slot transitions to OCCUPIED)* |

---

## 6. CORE WORKFLOW: EXIT (CHECKOUT & PAYMENT)

| Endpoint | Method | Caller | Request Payload (In) | Response (Out) |
| :--- | :--- | :--- | :--- | :--- |
| `/tickets/{ticketNumber}`| GET | Staff_Exit | `null` | `{ "session": ParkingSession, "calculated_charge": "decimal", "entry_time": "timestamp" }` |
| `/tickets/search` | GET | Staff_Exit | `?license_plate=str` | `{ "session": ParkingSession, "calculated_charge": "decimal" }` <br> *(Fallback for lost ticket)* |
| `/payments` | POST | Staff_Exit | `{ "session_id": "uuid", "amount": "decimal", "payment_status": "COMPLETED" }` | `Payment` object <br> *(Logs Server-generated Timestamp)* |
| `/sessions/{id}/exit` | POST | Staff_Exit | `{ "payment_id": "uuid" }` | `{ "status": "COMPLETED", "exit_time": "timestamp" }` <br> *(Frees up Slot or Area Capacity)* |

---

## 7. PRICING RULES

| Endpoint | Method | Caller | Request Payload (In) | Response (Out) |
| :--- | :--- | :--- | :--- | :--- |
| `/pricing-rules` | POST | Admin | `{ "vehicle_type": "enum", "rule_type": "enum", "base_rate": "decimal", "hourly_rate": "decimal" }` | `PricingRule` object |
| `/pricing-rules` | GET | Admin | `null` | List of `PricingRule` objects |
| `/pricing-rules/{id}` | PUT | Admin | `{ "base_rate": "decimal", "hourly_rate": "decimal", "is_active": "bool" }` | Updated `PricingRule` object |

---

## 8. OVERSIGHT & AUDITING

| Endpoint | Method | Caller | Request Payload (In) | Response (Out) |
| :--- | :--- | :--- | :--- | :--- |
| `/audit-logs` | GET | Admin | `?action_type=MANUAL_OVERRIDE & start_date=iso_date` | List of `AuditLog` objects showing Staff ID, Original Slot, Chosen Slot, and Server Timestamp |