# Enhancements — payments, entry/exit, features, analytics, demo data

This records what changed, the decisions behind it, and how existing data is handled.

## Data safety

- No table, column or row is dropped, truncated or rewritten. Existing users, facilities, slots, sessions, tickets and payments keep working unchanged.
- Schema additions: `facility_payment_methods`, `feature_locations`; nullable columns on `payments`, `parking_sessions`, `parking_features`; analytics indexes; widened enum CHECK constraints. See `backend/src/main/resources/db/migration/V20261201_01__payments_features_analytics.sql` (idempotent, verified against the pre-change schema and with `ddl-auto=validate`).
- Legacy rows are interpreted safely: features without a category are `OTHER` / `ACTIVE`; licence plates stored with spaces, hyphens or lower case still match (comparison normalises the stored value too); sessions prepaid under the old "expected duration" rule still get their refund at exit.

## Entry

- Registration number is mandatory and validated (4–12 letters and digits, at least one of each; spaces and hyphens allowed and ignored for matching).
- One active session or live slot hold per vehicle per facility, enforced under a PostgreSQL advisory lock so two gates cannot race.
- A ticket is only issued when a pricing rule covers the vehicle and area (otherwise the session could never be checked out).
- Entry time comes only from the server clock. The **Expected parking duration** field is removed from the console and ignored by the API.
- **Pay at entry** now charges the minimum chargeable period (e.g. base + first hour). The real stay is priced at exit and any balance is collected then. Previously the fee depended on a guessed duration.
- The ticket response carries everything printed: ticket number, registration, vehicle type, facility, area/slot, entry date and time, tariff, payment state, and directions to a requested feature.

## Exit

- One lookup accepts a ticket number or a registration number (`GET /tickets/lookup?query=`). Closed or foreign tickets get a specific message.
- `SessionChargeService` is the single source of the fee: entry tickets, exit quotes, payment collection, exit completion and reports all use it. A 15-minute grace period after full payment keeps the price stable while the vehicle drives to the barrier.
- A vehicle cannot leave with an unpaid balance. `POST /sessions/{id}/exit` returns 409 until it is settled. A completed session cannot be exited again.
- Administrators can authorise an exit with an unpaid balance: `POST /sessions/{id}/override-exit` with a reason of at least 10 characters. The waived amount and reason are stored on the session and audited as `EXIT_OVERRIDE`.
- The final charge is frozen on the session when it closes.

## Payments

- Per-facility configuration of Cash, UPI, Card, Other and Bank transfer (`/payment-settings`, admin only). Facilities without saved settings keep the original behaviour (counter methods on, bank transfer off).
- Bank transfer needs account holder, account number (9–18 digits), bank name and a valid IFSC; branch and UPI ID are optional. The account number is AES-GCM encrypted at rest and never written to logs or audit notes (only the last four digits).
- Staff get enabled methods and payee details from `/payment-settings/available` (authenticated, not public) so they can show customers where to pay.
- **A bank transfer is never treated as paid on selection.** It is stored as `PENDING` with the customer's UTR (unique per facility). It is excluded from revenue and the vehicle cannot exit until exit staff or an administrator confirms (`COMPLETED`) or rejects (`FAILED`, reason required) it via `POST /payments/{id}/verify`.
- Payments record which operator took them and who verified them.

## Features

- Features have a category (EV charging, accessible, covered, camera, elevator, restroom, car wash, valet, other), description, status (active, maintenance, inactive) and any number of locations.
- Each location has an identifier, optional parking area, floor, zone, nearby slot, directions, status (available, in use, out of service) and category-specific attributes. EV charging points require a connector type and power (kW).
- Full CRUD for administrators (`POST/PUT/DELETE /parking-features`). Deleting detaches the feature from areas and slots. A feature referenced by past parking requests must be set to Inactive instead of deleted, so history stays intact.
- Entry staff see features and locations; tickets show directions when a feature was requested.

## Reports and analytics

- `GET /reports/analytics` (admin): KPIs with prior-period comparison, revenue and traffic time series (day, week or month), current occupancy by area, vehicle mix, payment mix, hourly arrivals and average occupancy, a weekday × hour heatmap, area performance and length-of-stay distribution. Filters: date range, time zone, granularity, area, vehicle type, payment method.
- Revenue is cash-basis: completed payments by payment time minus refunds. Pending transfers and waived amounts are shown separately and not counted as revenue.
- `GET /reports/sessions`: paged, filterable session records with charge and paid amounts, used for the table and CSV export.
- "Facility-wise" performance is shown per parking area because every administrator account is scoped to one facility.

## Security and reliability fixes found along the way

- The live WebSocket (`/ws/live`) previously accepted anonymous connections from any origin and broadcast every facility's plates, tickets and alerts to everyone. It now requires a valid access token (`?token=`), checks the origin against the configured CORS origins, and only delivers the caller's facility events.
- The daily summary no longer loads every session and payment, and it subtracts refunds so it agrees with the analytics figures.

## Demo data

See `backend/README.md` → *Sample data for demonstrations*.

## Known limitations

- New interface text is English. The Hindi and Marathi dictionaries fall back to English for new labels.
- Card and UPI remain operator-confirmed counter payments. There is no online payment gateway.
- Bank-account encryption keys derive from the JWT secret unless `PARKASSIST_DATA_KEY` is set.
