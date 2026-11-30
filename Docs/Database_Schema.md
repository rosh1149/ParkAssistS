# ParkAssist — Final Database Schema

## 1. System & Access Management

### 1.1 Facility

**Root entity.** Every facility-specific operational record is associated with a Facility to maintain strict facility-level data isolation.

| Column                 | Type      | Attributes / Constraints                 |
| ---------------------- | --------- | ---------------------------------------- |
| `id`                   | UUID      | Primary Key                              |
| `name`                 | VARCHAR   | Mandatory                                |
| `facility_type`        | ENUM      | `MALL`, `PRIVATE`, `COMMERCIAL`, `OTHER` |
| `address`              | TEXT      | Optional                                 |
| `hold_timeout_seconds` | INT       | Default `120`, configurable              |
| `created_at`           | TIMESTAMP | Server-generated                         |

---

### 1.2 User

Represents Admin and Staff accounts.

| Column          | Type      | Attributes / Constraints              |
| --------------- | --------- | ------------------------------------- |
| `id`            | UUID      | Primary Key                           |
| `facility_id`   | UUID      | FK → `Facility(id)`, Mandatory        |
| `username`      | VARCHAR   | Unique, Mandatory                     |
| `password_hash` | VARCHAR   | Mandatory                             |
| `role`          | ENUM      | `ADMIN`, `STAFF_ENTRY`, `STAFF_EXIT`  |
| `name`          | VARCHAR   | Mandatory                             |
| `shift_zone`    | VARCHAR   | Optional, e.g. `Gate A`, `North Exit` |
| `is_active`     | BOOLEAN   | Default `TRUE`                        |
| `created_at`    | TIMESTAMP | Server-generated                      |
| `last_login_at` | TIMESTAMP | Nullable                              |

**Rules:**

* Every user belongs to a facility.
* Admin manages the facility and its staff.
* Staff accounts are individually identifiable.
* Passwords are stored as hashes, never plain text.

---

# 2. Space Management

## 2.1 ParkingArea

Represents a physical parking area, floor, zone, open area, etc.

| Column              | Type    | Attributes / Constraints                              |
| ------------------- | ------- | ----------------------------------------------------- |
| `id`                | UUID    | Primary Key                                           |
| `facility_id`       | UUID    | FK → `Facility(id)`, Mandatory                        |
| `name`              | VARCHAR | Mandatory, e.g. `Floor 1`, `Open Two-Wheeler Ground`  |
| `area_type`         | ENUM    | `SLOT_BASED`, `CAPACITY_BASED`                        |
| `max_capacity`      | INT     | Mandatory for `CAPACITY_BASED`; NULL for `SLOT_BASED` |
| `current_occupancy` | INT     | Default `0`                                           |
| `status`            | ENUM    | `AVAILABLE`, `FULL`, `BLOCKED`                        |

### Rules

For `SLOT_BASED`:

* `max_capacity` is NULL.
* Individual `ParkingSlot` records represent capacity.

For `CAPACITY_BASED`:

* `max_capacity` is mandatory.
* `ParkingSlot` records are not required.
* `current_occupancy` tracks the number of occupied vehicles.

---

## 2.2 ParkingSlot

Represents an individually identifiable parking space.

| Column        | Type      | Attributes / Constraints                      |
| ------------- | --------- | --------------------------------------------- |
| `id`          | UUID      | Primary Key                                   |
| `area_id`     | UUID      | FK → `ParkingArea(id)`, Mandatory             |
| `slot_number` | VARCHAR   | Mandatory, e.g. `A-12`                        |
| `status`      | ENUM      | `AVAILABLE`, `OCCUPIED`, `HELD`, `BLOCKED`    |
| `held_until`  | TIMESTAMP | Nullable; used for temporary concurrency hold |

---

# 3. Parking Features & Compatibility

## 3.1 ParkingFeature

Admin-defined facility feature tags.

Examples:

* EV Charging
* Elevator
* Main Entrance
* Accessible
* Covered
* Premium

| Column         | Type    | Attributes / Constraints       |
| -------------- | ------- | ------------------------------ |
| `id`           | UUID    | Primary Key                    |
| `facility_id`  | UUID    | FK → `Facility(id)`, Mandatory |
| `feature_name` | VARCHAR | Mandatory                      |

---

## 3.2 SlotFeatureMapping

Many-to-many mapping between parking slots and features.

| Column       | Type | Attributes / Constraints  |
| ------------ | ---- | ------------------------- |
| `slot_id`    | UUID | FK → `ParkingSlot(id)`    |
| `feature_id` | UUID | FK → `ParkingFeature(id)` |

**Primary Key:** (`slot_id`, `feature_id`)

---

## 3.3 AreaFeatureMapping

Many-to-many mapping between parking areas and features.

| Column       | Type | Attributes / Constraints  |
| ------------ | ---- | ------------------------- |
| `area_id`    | UUID | FK → `ParkingArea(id)`    |
| `feature_id` | UUID | FK → `ParkingFeature(id)` |

**Primary Key:** (`area_id`, `feature_id`)

This allows features to apply to either:

* an entire parking area
* an individual slot

---

## 3.4 SlotVehicleTypeMapping

Defines which vehicle types can use a slot.

| Column         | Type | Attributes / Constraints                          |
| -------------- | ---- | ------------------------------------------------- |
| `slot_id`      | UUID | FK → `ParkingSlot(id)`                            |
| `vehicle_type` | ENUM | `TWO_WHEELER`, `FOUR_WHEELER`, `COMMERCIAL`, `EV` |

**Primary Key:** (`slot_id`, `vehicle_type`)

---

## 3.5 AreaVehicleTypeMapping

Defines which vehicle types can use a capacity-based parking area.

| Column         | Type | Attributes / Constraints                          |
| -------------- | ---- | ------------------------------------------------- |
| `area_id`      | UUID | FK → `ParkingArea(id)`                            |
| `vehicle_type` | ENUM | `TWO_WHEELER`, `FOUR_WHEELER`, `COMMERCIAL`, `EV` |

**Primary Key:** (`area_id`, `vehicle_type`)

---

# 4. Core Operations

## 4.1 Vehicle

Represents a vehicle entering the facility.

| Column          | Type    | Attributes / Constraints                          |
| --------------- | ------- | ------------------------------------------------- |
| `id`            | UUID    | Primary Key                                       |
| `vehicle_type`  | ENUM    | `TWO_WHEELER`, `FOUR_WHEELER`, `COMMERCIAL`, `EV` |
| `license_plate` | VARCHAR | Optional                                          |

`license_plate` is optional because the primary exit mechanism is the ticket number.

---

## 4.2 Ticket

Represents the parking ticket issued at entry.

| Column          | Type      | Attributes / Constraints |
| --------------- | --------- | ------------------------ |
| `id`            | UUID      | Primary Key              |
| `ticket_number` | VARCHAR   | Unique, Mandatory        |
| `issued_at`     | TIMESTAMP | Server-generated         |

---

## 4.3 ParkingRequirement

Stores the requirement provided by the customer at entry.

| Column                 | Type      | Attributes / Constraints             |
| ---------------------- | --------- | ------------------------------------ |
| `id`                   | UUID      | Primary Key                          |
| `session_id`           | UUID      | FK → `ParkingSession(id)`, Mandatory |
| `preference_type`      | ENUM      | `ANY`, `LOWEST_PRICE`, `FEATURE`     |
| `requested_feature_id` | UUID      | FK → `ParkingFeature(id)`, Nullable  |
| `created_at`           | TIMESTAMP | Server-generated                     |

### Examples

```text
Car + ANY
Car + LOWEST_PRICE
Car + FEATURE + Elevator
EV + FEATURE + EV Charging
```

---

## 4.4 ParkingSession

Central transaction entity connecting vehicle, facility, staff, ticket, and parking location.

| Column           | Type      | Attributes / Constraints                                    |
| ---------------- | --------- | ----------------------------------------------------------- |
| `id`             | UUID      | Primary Key                                                 |
| `facility_id`    | UUID      | FK → `Facility(id)`, Mandatory                              |
| `ticket_id`      | UUID      | FK → `Ticket(id)`, Mandatory                                |
| `vehicle_id`     | UUID      | FK → `Vehicle(id)`, Mandatory                               |
| `area_id`        | UUID      | FK → `ParkingArea(id)`, Mandatory                           |
| `slot_id`        | UUID      | FK → `ParkingSlot(id)`, Nullable for capacity-based parking |
| `entry_staff_id` | UUID      | FK → `User(id)`, Mandatory                                  |
| `exit_staff_id`  | UUID      | FK → `User(id)`, Nullable until exit                        |
| `entry_time`     | TIMESTAMP | Server-generated                                            |
| `exit_time`      | TIMESTAMP | Nullable, server-generated                                  |
| `status`         | ENUM      | `ACTIVE`, `COMPLETED`                                       |

### Rules

* `slot_id` is required for slot-based parking.
* `slot_id` is NULL for capacity-based parking.
* Only one active session may occupy a slot.
* Exit completes the session and releases capacity.

---

# 5. Pricing

## 5.1 PricingRule

Defines the pricing model configured by the Admin.

| Column           | Type    | Attributes / Constraints                          |
| ---------------- | ------- | ------------------------------------------------- |
| `id`             | UUID    | Primary Key                                       |
| `facility_id`    | UUID    | FK → `Facility(id)`, Mandatory                    |
| `vehicle_type`   | ENUM    | `TWO_WHEELER`, `FOUR_WHEELER`, `COMMERCIAL`, `EV` |
| `rule_type`      | ENUM    | `FLAT`, `HOURLY`, `DAILY`, `SLAB`                 |
| `base_rate`      | DECIMAL | Mandatory                                         |
| `hourly_rate`    | DECIMAL | Nullable                                          |
| `payment_timing` | ENUM    | `PAY_AT_ENTRY`, `PAY_AT_EXIT`                     |

---

## 5.2 PricingSlab

Stores individual slabs for slab-based pricing.

| Column            | Type    | Attributes / Constraints     |
| ----------------- | ------- | ---------------------------- |
| `id`              | UUID    | Primary Key                  |
| `pricing_rule_id` | UUID    | FK → `PricingRule(id)`       |
| `min_duration`    | INT     | Mandatory                    |
| `max_duration`    | INT     | Nullable for open-ended slab |
| `amount`          | DECIMAL | Mandatory                    |

### Example

```text
0–2 hours   → ₹50
2–4 hours   → ₹100
4–8 hours   → ₹150
```

This avoids storing multiple slab values in a single pricing row.

---

# 6. Payment

Represents recorded payment for a parking session.

| Column           | Type      | Attributes / Constraints             |
| ---------------- | --------- | ------------------------------------ |
| `id`             | UUID      | Primary Key                          |
| `session_id`     | UUID      | FK → `ParkingSession(id)`, Mandatory |
| `amount`         | DECIMAL   | Final calculated charge              |
| `payment_status` | ENUM      | `PENDING`, `COMPLETED`               |
| `payment_method` | ENUM      | `CASH`, `UPI`, `CARD`, `OTHER`       |
| `payment_time`   | TIMESTAMP | Server-generated                     |

The MVP records payments but does not integrate an external payment gateway.

---

# 7. Auditing

## 7.1 AuditLog

Tracks critical system and staff actions.

| Column             | Type      | Attributes / Constraints         |
| ------------------ | --------- | -------------------------------- |
| `id`               | UUID      | Primary Key                      |
| `facility_id`      | UUID      | FK → `Facility(id)`, Mandatory   |
| `staff_id`         | UUID      | FK → `User(id)`, Mandatory       |
| `action_type`      | ENUM      | See below                        |
| `original_slot_id` | UUID      | FK → `ParkingSlot(id)`, Nullable |
| `manual_slot_id`   | UUID      | FK → `ParkingSlot(id)`, Nullable |
| `timestamp`        | TIMESTAMP | Server-generated                 |
| `notes`            | TEXT      | Optional                         |

### Action Types

```text
MANUAL_OVERRIDE
ENTRY_CREATED
ENTRY_DENIED
TICKET_ISSUED
STATUS_CHANGED
PAYMENT_RECORDED
EXIT_COMPLETED
SLOT_BLOCKED
```

For manual overrides:

* `original_slot_id` stores the system recommendation.
* `manual_slot_id` stores the staff-selected slot.

---

# 8. Main Relationships

```text
Facility
│
├── User
│
├── ParkingArea
│   └── ParkingSlot
│
├── ParkingFeature
│   ├── SlotFeatureMapping
│   └── AreaFeatureMapping
│
├── PricingRule
│   └── PricingSlab
│
├── ParkingSession
│   ├── Vehicle
│   ├── Ticket
│   ├── ParkingRequirement
│   ├── Payment
│   └── User
│
└── AuditLog
```

Vehicle compatibility is represented through:

```text
ParkingSlot
    └── SlotVehicleTypeMapping

ParkingArea
    └── AreaVehicleTypeMapping
```

---

# 9. Facility-Level Data Isolation

Every facility-specific record must ultimately be traceable to its Facility.

The application must enforce:

```text
Facility A
    ↓
Only Facility A Users
    ↓
Only Facility A Areas / Slots
    ↓
Only Facility A Sessions
    ↓
Only Facility A Payments / Reports / Audit Logs
```

An Admin from Facility A must never be able to access Facility B's operational data.

---

# 10. Parking State Model

## Slot-Based

```text
AVAILABLE
    ↓
HELD
    ↓
OCCUPIED
    ↓
AVAILABLE
```

or:

```text
AVAILABLE
    ↓
HELD
    ↓
BLOCKED
```

depending on the operation.

## Capacity-Based

```text
Capacity = 50
Occupied = 30
Available = 20
```

Entry:

```text
Occupied = 31
Available = 19
```

Exit:

```text
Occupied = 30
Available = 20
```

---

# 11. Concurrency Hold

When a slot is selected for assignment:

```text
AVAILABLE
     ↓
HELD
     ↓
ASSIGNED / OCCUPIED
```

The `held_until` timestamp determines when an abandoned hold expires.

The duration is configured by:

```text
Facility.hold_timeout_seconds
```

Default:

```text
120 seconds
```

The final assignment must be transaction-safe so two staff members cannot successfully assign the same slot.

---

# 12. Important Constraints

The implementation should enforce at least these rules:

### User

* Username must be unique.
* Password must be stored as a hash.
* Inactive users cannot log in.

### ParkingArea

* Capacity is required for `CAPACITY_BASED`.
* Capacity is NULL for `SLOT_BASED`.
* Occupancy cannot exceed capacity.

### ParkingSlot

* Slot number must be unique within its parking area.
* Blocked or occupied slots cannot be allocated.
* Held slots cannot be assigned to another session.

### ParkingSession

* A completed session cannot be checked out again.
* Slot-based sessions require `slot_id`.
* Capacity-based sessions have `slot_id = NULL`.

### Ticket

* Ticket number must be unique.

### Payment

* Exit cannot be finalized without the required payment status.

### Audit

* Manual override must record original recommendation and manual selection.
* Critical actions must contain executing user and server timestamp.

---

# 13. Final Entity List

The implementation will use these main entities:

```text
1. Facility
2. User
3. ParkingArea
4. ParkingSlot
5. ParkingFeature
6. Vehicle
7. ParkingRequirement
8. Ticket
9. ParkingSession
10. PricingRule
11. PricingSlab
12. Payment
13. AuditLog
```

Plus these mapping tables:

```text
14. SlotFeatureMapping
15. AreaFeatureMapping
16. SlotVehicleTypeMapping
17. AreaVehicleTypeMapping
```

This version is now the **implementation-ready database schema** for ParkAssist.
