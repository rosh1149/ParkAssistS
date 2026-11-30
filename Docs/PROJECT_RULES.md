# ParkAssist: Project Rules & Locked Decisions

This document serves as the single source of truth for the core architectural and business rules of the ParkAssist system.

## 1. Roles
*   **Admin:** Facility manager/owner.
*   **Staff:** Ground-level operators handling daily parking logistics.

## 2. Parking Models
*   **Slot-based:** Exact physical space assignment (e.g., Floor 1, Slot A-12).
*   **Capacity-based:** Zone/Area limit assignment without specific slot numbers (e.g., Open Ground: 45/50 occupied).

## 3. Staff Operations
*   **Entry:** Handling incoming vehicles, system-guided allocation, and ticket generation.
*   **Exit:** Processing outgoing vehicles, retrieving sessions, and payment collection.

## 4. Main Entities
1.  `Facility`
2.  `User` (Admin/Staff)
3.  `ParkingArea`
4.  `ParkingSlot`
5.  `ParkingFeature`
6.  `Vehicle`
7.  `ParkingSession`
8.  `Ticket`
9.  `PricingRule`
10. `Payment`
11. `AuditLog`

---

## 5. Capabilities & Permissions

### What Admin Can Do
*   Configure the `Facility` (add/edit `ParkingArea` and `ParkingSlot`).
*   Define and assign `ParkingFeature` tags (e.g., EV, Elevator).
*   Set and modify `PricingRule` configurations.
*   Create, edit, and manage `User` (Staff) accounts and shifts.
*   View all facility data, reports, and the `AuditLog`.
*   *Note: Admins cannot operate Entry/Exit workflows directly unless logged in with a Staff role.*

### What Staff Can Do
*   Log into their specific operational portal (Entry or Exit).
*   Input vehicle details and customer requirements.
*   Accept the system's automated slot assignment.
*   Manually override the system's assignment if operationally necessary.
*   Generate `Ticket`s for entry.
*   Process checkout via Ticket Number (or fallback Vehicle Number search).
*   Record `Payment` upon exit.

---

## 6. System Rules & Constraints

### The Allocation Algorithm & The Map
*   **Automated Assignment is Primary:** Staff **do not** have to manually search for or select a slot. Upon entering vehicle details, the system algorithm *automatically* determines and assigns the most suitable available slot.
*   **Visual Map:** The interactive parking map is strictly for **visual reference and operational awareness**. It is not intended for primary slot selection during the standard entry workflow.

### Mandatory Fields (System-Enforced)
*   **Entry Workflow:** Vehicle Type, Staff ID, Server-Generated Entry Timestamp.
*   **Exit Workflow:** Ticket Number (or Vehicle Number for lost tickets), Server-Generated Exit Timestamp, Payment Status.
*   **Audit Logging:** Every manual override, payment, and status change *must* log the executing User ID and Timestamp.

### Configurable Elements (By Admin)
*   Facility layout (number of floors, zones, slots).
*   Capacity limits for non-slotted areas.
*   Custom feature tags (EV, VIP, Accessible).
*   Pricing structures (flat, hourly, slab).
*   Payment collection timing (Pay-at-Entry vs. Pay-at-Exit).
*   Temporary slot "Hold" timeout duration.

### Exception Handling Rules

**1. What happens when parking is full?**
*   The system explicitly prevents standard assignment and flags a **"No Suitable Slot"** alert.
*   The system checks for partial matches (e.g., "Car slots full, but two-wheeler area available") and presents alternative options to the Staff.
*   Staff must either offer the alternative or verbally decline the vehicle entry.

**2. What happens when a slot is manually overridden?**
*   If Staff chooses to reject the algorithm's automatic assignment and selects a different slot, the system allows it but enforces strict auditing.
*   The `AuditLog` records the exact override event: Staff ID, Original System Recommendation, Staff's Manual Choice, and Timestamp.
*   The manually selected slot instantly transitions to the `Held` state to prevent concurrency conflicts.