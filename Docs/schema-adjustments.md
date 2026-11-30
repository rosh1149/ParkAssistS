# Schema Adjustments

These adjustments reconcile the existing final schema with the locked lifecycle and domain requirements. They preserve the external REST contract where practical and avoid destructive database changes.

## ParkingRequirement lifecycle

The existing schema makes `ParkingRequirement.session_id` mandatory, but the customer requirement is collected before allocation and before a `ParkingSession` exists. Model the requirement with a required vehicle/request association and a nullable `session_id`. Create it before allocation; attach the session after successful entry. This removes the circular creation dependency. The session association remains optional for denied or abandoned entry requests.

## Vehicle category and EV characteristic

The schema's single `vehicle_type` enum treats `EV` as mutually exclusive with physical vehicle category, preventing an EV car or EV two-wheeler from being classified correctly. Internally represent `vehicle_category` as `TWO_WHEELER`, `FOUR_WHEELER`, or `COMMERCIAL`, and represent electric capability with `is_ev`. Compatibility checks compare physical category and EV requirements independently. Existing API enum values should be accepted where feasible through DTO mapping; `EV` maps to a valid physical category only when that category is supplied, rather than inventing one.

Vehicle visit records also carry `facility_id` so direct vehicle identifiers used during entry cannot be replayed across facilities. This is additive and aligns vehicle lookup with the facility-isolation rule.

## Pricing scope

Add nullable `parking_area_id` to `PricingRule`. A null area means a facility-wide default; a specific area means an override for that area. Resolve an applicable area-specific rule before the facility default. Keep pricing at facility/area scope; no slot-specific pricing is needed. Enforce uniqueness for the applicable facility, area scope, and vehicle category so conflicting active rules cannot overlap.

## Audit actor semantics

The existing `staff_id` relationship refers to a User but excludes the ADMIN role semantically. The actor is the executing user for all audit events. Map the Java relationship to `actorUser` and use the physical `staff_id` column initially if changing the existing database column is not warranted. New schema/migrations may name the column `actor_user_id`; never authorize or report based on the legacy column name's staff-only implication.

## Temporary assignment persistence

The workflow/API requires an assignment identifier and expiry between recommendation and session creation, but the documented schema has no durable assignment record. Add `ParkingAssignment` with facility, vehicle, area, nullable slot, entry user, expiry timestamp, and status (`HELD`, `CONSUMED`, `EXPIRED`). The slot/capacity reservation and assignment row are written under the same transaction and location lock; session creation consumes an unexpired assignment. This allows restart-safe expiry checks and prevents client-provided recommendations from being treated as reservations.

## Existing contract and compatibility notes

- The database schema describes `ParkingRequirement` but omits it from the main entity list; it remains a first-class domain entity.
- The API document's `email` fields conflict with the existing unique `username` model. Authentication and staff DTOs need one consistent identifier contract; do not silently add an email identity column without a product requirement.
- Database changes must be additive and data-preserving. Do not use `create-drop` or drop the developer database/schema. Validate generated schema and constraints against PostgreSQL before claiming the database gate passes.
