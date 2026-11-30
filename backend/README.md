# ParkAssist Backend

Spring Boot 4.1.1 modular monolith, Java 25 target, PostgreSQL, Spring Security, and JPA.

## Prerequisites

- Java 25 or newer
- PostgreSQL with a `parkassist` database
- Maven Wrapper (`mvnw.cmd` on Windows)

## Configuration

Set the database password and JWT key outside source control. The JWT key must be base64 that decodes to at least 32 bytes.

PowerShell example:

```powershell
$env:PARKASSIST_DB_URL = 'jdbc:postgresql://localhost:5432/parkassist'
$env:PARKASSIST_DB_USERNAME = 'postgres'
$env:PARKASSIST_DB_PASSWORD = '<database password>'
$env:PARKASSIST_JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:PARKASSIST_CORS_ORIGINS = 'http://localhost:5173'
```

`PARKASSIST_DB_URL` defaults to the local `parkassist` database, the username defaults to `postgres`, and the development CORS origin defaults to `http://localhost:5173`. `PARKASSIST_DB_PASSWORD` and `PARKASSIST_JWT_SECRET` are required at runtime.

## Run and test

```powershell
.\mvnw.cmd clean test
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\mvnw.cmd spring-boot:run
```

Tests use `PARKASSIST_TEST_DB_URL`, which defaults to the separate local `parkassist_test` database, and `PARKASSIST_TEST_DB_USERNAME` (default `postgres`). `PARKASSIST_TEST_DB_PASSWORD` is required; do not copy `PARKASSIST_DB_PASSWORD` into it, and do not point test runs at production. No test database or credentials are provisioned by Maven. Startup uses Hibernate `ddl-auto=update`; it does not drop the database or schema.

The `dev` profile creates the login page's demo facility and any missing demo accounts at startup. Existing accounts are never modified. Do not activate this profile in production.

For an existing PostgreSQL database, apply `src/main/resources/db/migration/V20261130_01__users_mfa_enabled_default_false.sql` once. For the controlled one-time administrator recovery flow, also review and apply `src/main/resources/db/migration/V20261130_02__admin_bootstrap_recovery.sql`. The latter creates bootstrap state and allows a system-attributed audit row only for `ADMIN_BOOTSTRAPPED`; it does not delete or update existing facilities, users, parking data, or passwords. The project does not run SQL migrations automatically.

### December 2026 enhancements (payments, features, analytics)

For an existing database, back it up and apply `src/main/resources/db/migration/V20261201_01__payments_features_analytics.sql` once:

```powershell
psql -h localhost -U postgres -d parkassist -f src/main/resources/db/migration/V20261201_01__payments_features_analytics.sql
```

It only adds tables, nullable columns, indexes and widened CHECK constraints, never updates or deletes rows, and is safe to re-run. Apply it to `parkassist_test` as well, or let the test run's Hibernate `update` create the new tables.

Because Hibernate `update` cannot widen existing enum CHECK constraints, the backend also widens them at startup when they are missing new values such as `BANK_TRANSFER`. This changes no data. Set `app.schema.sync-enum-checks=false` to disable it if schema changes must only come from the SQL file.

Optional: `PARKASSIST_DATA_KEY` (base64 of 32 random bytes) encrypts stored bank account numbers. Without it, a key is derived from `PARKASSIST_JWT_SECRET`, so set a dedicated data key **before** you ever rotate the JWT secret, or re-enter the bank account afterwards.

### Sample data for demonstrations

The opt-in `demo-data` profile adds about 90 days of realistic history (sessions, payments by method, a few verified bank transfers and admin override exits) plus vehicles currently parked and two transfers awaiting verification:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev,demo-data'          # 'dev' also creates the demo accounts
$env:PARKASSIST_DEMO_FACILITY_ID = '<facility uuid>'   # required only if the database has more than one facility
.\mvnw.cmd spring-boot:run
```

It is additive and conservative. It reuses existing areas, pricing and features, and creates a sample layout only when the facility has none. Live vehicles only take slots that are currently free. Seeded tickets start with `DM-`, and a second run does nothing. It never writes payment/bank settings. Remove `demo-data` from the profiles afterwards. Optional: `PARKASSIST_DEMO_DAYS` (default 90) and `PARKASSIST_DEMO_TIMEZONE` (default `Asia/Kolkata`).

## First use

1. `POST /auth/onboarding` creates the first facility and its ADMIN user atomically.
2. `POST /auth/login` accepts `username` and `password`, returning an HS256 bearer token.
3. Send `Authorization: Bearer <token>` to protected endpoints.
4. `/auth/me` returns the authenticated user and facility identity.

After initial setup, onboarding requires an authenticated administrator or a valid, unused invitation created by an administrator. No shared default invitation code is accepted.

If existing facilities have no administrator, recovery can create one for an explicitly supplied existing `facilityId` without creating a facility:

1. Review and apply the admin-recovery migration above, back up the database, and confirm the exact facility ID to retain.
2. Set `PARKASSIST_ADMIN_RECOVERY_TOKEN` to a securely generated secret of at least 32 characters, then restart the backend. The token is not given a default value.
3. Submit one `POST /auth/admin-recovery` with `X-Admin-Recovery-Token` and JSON fields `facilityId`, `name`, `username`, and a password you choose.
4. After success, remove `PARKASSIST_ADMIN_RECOVERY_TOKEN` from the runtime environment and restart the backend. The database bootstrap state also rejects further recovery after an ADMIN exists.

The endpoint does not select a facility automatically. It uses the application's password encoder, sets MFA disabled until configured by the account owner, and writes a system-attributed audit event. Do not send the recovery token or password to logs or source control.

API docs are generated at `/v3/api-docs` and `/swagger-ui/index.html`. Endpoints are role-scoped; request DTOs do not accept facility IDs for operational access.

## Limitations

- Payment capture records a payment method and amount; no external payment gateway is integrated.
- The current reporting endpoints return facility-scoped MVP datasets without pagination.
- Login uses the existing unique `username` identity; legacy API examples that say `email` are not implemented as a separate identity field.
