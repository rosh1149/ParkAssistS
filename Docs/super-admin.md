# Super Admin platform

The Super Admin role manages ParkAssist across all facilities. This document describes what it can do, how accounts and data are protected, and how existing installations are upgraded.

## Roles

| Role | Scope | Sign-in |
|---|---|---|
| `SUPER_ADMIN` | Whole platform, no facility | `/super-admin/login` only |
| `ADMIN` | One or more assigned facilities, one active at a time | `/` (facility app) |
| `STAFF_ENTRY`, `STAFF_EXIT` | Their own facility | `/` (facility app) |

- Each sign-in endpoint refuses the other kind of account. A Super Admin trying the facility login gets `403 USE_PLATFORM_LOGIN` and a link to the right page.
- `/platform/**` requires `SUPER_ADMIN` on the server, not just in the UI.
- Facility endpoints still take the facility from the token, never from the request.

## Provisioning the Super Admin

The Super Admin account is created once, from environment variables. See `backend/README.md`.

- **Idempotent:** after the first success, `platform_settings.super_admin_bootstrapped_at` is set and later starts do nothing.
- **No defaults:** there is no default password, and nothing is hard-coded.
- **Password policy:** at least 12 characters, with upper case, lower case, a digit and a symbol.
- **Safe failures:**
  - If the username already belongs to another account, nothing is created and that account is not changed.
  - The password is never logged.

## Facility lifecycle

**Statuses**
- `ACTIVE` facilities are usable and appear on the public "Find parking" page.
- `SUSPENDED` and `DEACTIVATED` facilities block every request made with that facility's tokens; users see the reason when they sign in.
- Suspending or deactivating a facility requires a reason, which is audited.

**Registration routes**
- **Super Admin registers** the facility directly, with a new administrator and/or existing administrators. It becomes active immediately.
- **Invitation:** the Super Admin issues a code and the facility owner fills in the public form. A registration request is stored with the password already hashed; no facility or account exists yet. The Super Admin then approves it (creating both) or rejects it with a reason. Either way the stored hash is cleared.
- **Pre-approved invitation:** same as the invitation route, but the facility is activated immediately. Use this only for vetted recipients.
- **Initial setup:** only while there is no facility and no Super Admin (fresh installs without a Super Admin).

**Duplicate check:** the same facility name in the same city is refused across facilities and pending requests.

## Invitations

Each invitation has:
- an expiry time (1–720 hours)
- a maximum number of uses (up to the platform setting) and a use count
- an optional "intended for" note
- an approval mode (requires approval, or pre-approved)
- the ability to be revoked

Validation happens on the server under a row lock, so concurrent use cannot exceed `maxUses`. Refused attempts are audited as `INVITATION_USE_DENIED`. Platform settings can switch invitation registration off entirely.

## Facility administrators

- An administrator can be assigned to several facilities (`facility_admin_assignments`). One of them is the home facility, which opens first after sign-in.
- The facility app shows a switcher. Switching issues new tokens scoped to the chosen facility.
- Each request is re-checked against the database. Any of these ends the session with a clear message:
  - account deactivated
  - access to the facility removed
  - facility suspended or deactivated
  - role changed
- Deactivating an administrator revokes their refresh tokens.

## Analytics

`/platform/analytics` takes a date range, time zone, granularity (day, week or month) and an optional list of facilities.

- **Revenue:** completed payments minus refunds. Pending and failed payments are excluded; bank transfers awaiting verification are shown separately.
- **Breakdowns:** revenue and entries/exits over time, utilisation, revenue and occupancy per facility, peak hours, vehicle mix, payment methods, registrations, and facilities by status.
- **Export:** the UI exports the facility comparison and the time series as CSV.

## Audit log

`platform_audit_logs` is append-only: a database trigger rejects `UPDATE`, `DELETE` and `TRUNCATE`.

**Recorded:**
- Super Admin sign-ins (successful and failed) and sign-outs
- password changes
- facility registration, edits and status changes
- registration decisions
- invitation creation, revocation and refusals
- administrator creation, assignment changes and activation changes
- facility switches
- settings changes

**Never stored:** detail fields whose names suggest passwords, tokens, secrets, codes, account numbers, hashes, OTPs or MFA data are dropped before writing.

**Viewing:** filter by date, action, actor, facility and outcome, and export as CSV.

## Upgrading an existing installation

Migration `V20261205_01__super_admin_platform.sql` runs automatically at startup. It:

- makes `users.facility_id` nullable (only `SUPER_ADMIN` may have none, enforced by a CHECK constraint);
- adds facility code, status, source and contact/capacity columns, and backfills existing facilities to `FAC-00001…`, `ACTIVE`, `LEGACY`;
- adds the invitation limits columns (legacy invitations require approval);
- creates `facility_admin_assignments`, and assigns every existing `ADMIN` to its current facility as home;
- creates `facility_registration_requests`, `platform_audit_logs` (with its append-only trigger) and `platform_settings`.

It deletes nothing, truncates nothing, and changes no password. The upgrade was verified against a database created by the previous release:

- **Data:** the facility, 10,285 parking sessions, 10,157 payments and 60 slots were unchanged.
- **Accounts:** the `admin` password hash was identical before and after, and `admin` was assigned to `FAC-00001`.
- **Restart:** a second start applied nothing.
