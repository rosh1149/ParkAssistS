# ParkAssist: Complete Operational Workflow

## 1. Admin Workflow (Configuration & Oversight)
1. **Login:** Admin logs into the system[cite: 1].
2. **Configure Facility:** Define number of floors, zones, and capacity limits for non-slotted areas[cite: 1]. Add/edit `ParkingArea` and `ParkingSlot`[cite: 1].
3. **Assign Features:** Define and attach `ParkingFeature` tags (e.g., EV, Elevator, Accessible) to specific slots or areas[cite: 1].
4. **Set Pricing:** Configure `PricingRule` structures (flat, hourly, slab) and payment collection timing (Pay-at-Entry vs. Pay-at-Exit)[cite: 1].
5. **Manage Staff:** Create `User` (Staff) accounts and assign shifts[cite: 1].
6. **Monitor System:** Oversee all facility data, generate reports, and review the `AuditLog`[cite: 1].

---

## 2. Entry Staff Workflow (Arrival & Assignment)
1. **Login:** Staff logs into the Entry portal[cite: 1].
2. **Input Details:** Vehicle arrives; Staff inputs Vehicle Type, Staff ID, and any customer requirements[cite: 1].
3. **Automated Search:** The system algorithm automatically searches for and assigns the most suitable available slot[cite: 1]. *Note: The visual map is used only for operational awareness, not for manual searching[cite: 1].*
4. **Availability Branching:**
   * **Path A (Parking Full):** System flags a "No Suitable Slot" alert[cite: 1]. System checks for alternative matches (e.g., car slots full, two-wheeler area available)[cite: 1]. Staff offers the alternative or declines entry[cite: 1].
   * **Path B (Slot Available):** System presents the automated assignment[cite: 1].
5. **Staff Action Branching:**
   * **Path 1 (Accept):** Staff accepts the system's automated slot assignment[cite: 1].
   * **Path 2 (Override):** Staff rejects the algorithm and manually selects a different slot[cite: 1]. System logs Staff ID, Original Recommendation, Manual Choice, and Timestamp in the `AuditLog`[cite: 1].
6. **Hold & Finalize:** The slot instantly transitions to a temporary `Held` state (based on Admin timeout duration) to prevent concurrency conflicts[cite: 1].
7. **Ticket Generation:** System generates a `Ticket` locking in the Server-Generated Entry Timestamp and mandatory Vehicle Type[cite: 1].
8. **Parking Session Begins:** Vehicle enters, and the space transitions from `Held` to Occupied.

---

## 3. Exit Staff Workflow (Checkout & Payment)
1. **Login:** Staff logs into the Exit portal[cite: 1].
2. **Identify Vehicle:** Staff inputs the `Ticket` Number (Primary) or searches by Vehicle Number (Fallback for lost tickets)[cite: 1].
3. **Retrieve Session:** System fetches the active `ParkingSession` and Server-Generated Entry Timestamp[cite: 1].
4. **Calculate Final Charge:** System automatically calculates fees based on the Admin-configured `PricingRule`[cite: 1].
5. **Process Payment:** Staff collects the fee and records the `Payment`[cite: 1]. System ensures Payment Status and Server-Generated Exit Timestamp are logged[cite: 1].
6. **Release Space:** Checkout is finalized, and the `ParkingSlot` or area capacity limit instantly resets to Available[cite: 1].