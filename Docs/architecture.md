# ParkAssist Backend Architecture

## Runtime

ParkAssist is a Spring Boot modular monolith under `com.parkassist`. Requests enter through REST controllers, are authorized with stateless JWT authentication, and reach feature-owned services. Spring Data JPA persists to PostgreSQL. Controllers exchange DTOs; JPA entities are not returned as JSON.

## Feature modules

- `auth`: first facility/admin onboarding, staff accounts, password encoding, login, JWT claims, and role authorization.
- `facility`: facility identity and self-service configuration.
- `parking`: vehicles, areas, slots, features, compatibility, requirements, and sessions.
- `allocation`: deterministic recommendation, alternatives, location holds, expiry, and assignment locking.
- `pricing`: scoped pricing rules, slabs, strategies, and charge calculation.
- `ticket`: ticket issuance and active-session lookup.
- `payment`: payment records and timing rules.
- `audit`: immutable action records with executing user identity.
- `reporting`: facility-scoped occupancy, history, revenue, and staff activity.
- `common`: API errors and OpenAPI metadata.

## Security and isolation

Access tokens are signed with HS256. The token identifies the user, role, and facility; services derive the facility from the verified token. Facility-scoped repository methods are used for record access. ADMIN, STAFF_ENTRY, and STAFF_EXIT permissions are enforced at controller boundaries. The API is stateless and accepts bearer tokens. CORS is limited to configured origins.

## Reservation and session lifecycle

Recommendations are advisory only. Assignment revalidates compatibility and availability while holding a pessimistic lock on the area and, for slot-based parking, the selected slot. A persistent assignment stores the requirement and expiry. Capacity-based areas reserve capacity under the same area lock. Session creation locks in area-slot-assignment order, consumes an unexpired hold, issues a ticket, creates a session, and marks a slot occupied. An expiry sweep releases stale holds.

Checkout locks the location and session, validates payment timing, completes the active session, and releases a slot or decrements capacity in the same transaction. All timestamps are server generated.

## Pricing

Facility-wide rules use a null `parking_area_id`; area-specific rules take precedence. Pricing strategy implementations cover FLAT, HOURLY, DAILY, and SLAB. Slab ranges are separate records, contiguous, and non-overlapping. Duration billing rounds from actual elapsed seconds.

## Database behavior

UUID identifiers and `Instant` timestamps are used. Enums are stored as strings. Hibernate uses the existing non-destructive `update` development behavior; no database or schema is dropped on startup. The schema adjustments are listed in [schema-adjustments.md](schema-adjustments.md).
