-- ParkAssist: Super Admin platform layer.
--
-- Applied automatically at startup by SchemaMigrationRunner inside one transaction, and recorded in
-- parkassist_schema_history. Idempotent and additive:
--   * no table, column or row is dropped or deleted;
--   * existing rows are only backfilled (new columns), never overwritten;
--   * every existing ADMIN keeps access to its current facility through an explicit assignment row.

-- 1. Users: platform administrators have no home facility --------------------------------------------------
ALTER TABLE users ALTER COLUMN facility_id DROP NOT NULL;

ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check
    CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT'));

ALTER TABLE users DROP CONSTRAINT IF EXISTS ck_users_facility_scope;
ALTER TABLE users ADD CONSTRAINT ck_users_facility_scope
    CHECK ((role = 'SUPER_ADMIN' AND facility_id IS NULL) OR (role <> 'SUPER_ADMIN' AND facility_id IS NOT NULL));

ALTER TABLE refresh_tokens ALTER COLUMN facility_id DROP NOT NULL;

-- 2. Facilities: status, unique code, contact and onboarding metadata ------------------------------------------
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS facility_code VARCHAR(16);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS status VARCHAR(16);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS status_reason VARCHAR(500);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS status_changed_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS registration_source VARCHAR(20);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS city VARCHAR(100);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS state VARCHAR(100);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS postal_code VARCHAR(12);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(20);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS contact_email VARCHAR(150);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS declared_capacity INTEGER;
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS floor_count INTEGER;
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS operating_hours VARCHAR(100);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS description VARCHAR(1000);
ALTER TABLE facilities ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP(6) WITH TIME ZONE;

UPDATE facilities SET status = 'ACTIVE' WHERE status IS NULL;
UPDATE facilities SET registration_source = 'LEGACY' WHERE registration_source IS NULL;
ALTER TABLE facilities ALTER COLUMN status SET DEFAULT 'ACTIVE';

ALTER TABLE facilities DROP CONSTRAINT IF EXISTS facilities_status_check;
ALTER TABLE facilities ADD CONSTRAINT facilities_status_check CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DEACTIVATED'));
ALTER TABLE facilities DROP CONSTRAINT IF EXISTS facilities_registration_source_check;
ALTER TABLE facilities ADD CONSTRAINT facilities_registration_source_check
    CHECK (registration_source IN ('LEGACY', 'INITIAL_SETUP', 'SUPER_ADMIN', 'INVITATION'));

CREATE SEQUENCE IF NOT EXISTS facility_code_seq START WITH 1;

DO $$
DECLARE
    facility_row RECORD;
BEGIN
    FOR facility_row IN SELECT id FROM facilities WHERE facility_code IS NULL ORDER BY created_at, id LOOP
        UPDATE facilities
        SET facility_code = 'FAC-' || lpad(nextval('facility_code_seq')::text, 5, '0')
        WHERE id = facility_row.id;
    END LOOP;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_facility_code ON facilities (facility_code);
CREATE INDEX IF NOT EXISTS idx_facility_status ON facilities (status);

-- 3. Invitations: usage limits, revocation, approval requirement ----------------------------------------------
ALTER TABLE invitations ADD COLUMN IF NOT EXISTS max_uses INTEGER;
ALTER TABLE invitations ADD COLUMN IF NOT EXISTS use_count INTEGER;
ALTER TABLE invitations ADD COLUMN IF NOT EXISTS is_active BOOLEAN;
ALTER TABLE invitations ADD COLUMN IF NOT EXISTS revoked_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE invitations ADD COLUMN IF NOT EXISTS revoked_by VARCHAR(100);
ALTER TABLE invitations ADD COLUMN IF NOT EXISTS requires_approval BOOLEAN;
ALTER TABLE invitations ADD COLUMN IF NOT EXISTS intended_for VARCHAR(150);
ALTER TABLE invitations ADD COLUMN IF NOT EXISTS created_by_user_id UUID;

UPDATE invitations SET max_uses = 1 WHERE max_uses IS NULL;
UPDATE invitations SET use_count = CASE WHEN used_at IS NULL THEN 0 ELSE 1 END WHERE use_count IS NULL;
UPDATE invitations SET is_active = TRUE WHERE is_active IS NULL;
-- Codes issued before this change were created by facility administrators. They keep working,
-- but a registration made with them now waits for Super Admin approval.
UPDATE invitations SET requires_approval = TRUE WHERE requires_approval IS NULL;

ALTER TABLE invitations DROP CONSTRAINT IF EXISTS invitations_role_check;
ALTER TABLE invitations ADD CONSTRAINT invitations_role_check
    CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT'));

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_invitations_created_by_user') THEN
        ALTER TABLE invitations ADD CONSTRAINT fk_invitations_created_by_user
            FOREIGN KEY (created_by_user_id) REFERENCES users (id);
    END IF;
END $$;

-- 4. Facility administrator assignments ------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS facility_admin_assignments (
    id                  UUID                        NOT NULL PRIMARY KEY,
    user_id             UUID                        NOT NULL REFERENCES users (id),
    facility_id         UUID                        NOT NULL REFERENCES facilities (id),
    assigned_by_user_id UUID REFERENCES users (id),
    assigned_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_admin_assignment_user_facility UNIQUE (user_id, facility_id)
);
CREATE INDEX IF NOT EXISTS idx_admin_assignment_facility ON facility_admin_assignments (facility_id);

-- Every existing facility administrator keeps access to the facility it already manages.
INSERT INTO facility_admin_assignments (id, user_id, facility_id, assigned_by_user_id, assigned_at)
SELECT gen_random_uuid(), u.id, u.facility_id, NULL, COALESCE(u.created_at, CURRENT_TIMESTAMP)
FROM users u
WHERE u.role = 'ADMIN' AND u.facility_id IS NOT NULL
ON CONFLICT (user_id, facility_id) DO NOTHING;

-- 5. Facility registration requests ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS facility_registration_requests (
    id                   UUID                        NOT NULL PRIMARY KEY,
    status               VARCHAR(16)                 NOT NULL
        CONSTRAINT facility_registration_requests_status_check CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    source               VARCHAR(20)                 NOT NULL
        CONSTRAINT facility_registration_requests_source_check
            CHECK (source IN ('LEGACY', 'INITIAL_SETUP', 'SUPER_ADMIN', 'INVITATION')),
    facility_name        VARCHAR(150)                NOT NULL,
    facility_type        VARCHAR(20)                 NOT NULL
        CONSTRAINT facility_registration_requests_facility_type_check
            CHECK (facility_type IN ('MALL', 'PRIVATE', 'COMMERCIAL', 'OTHER')),
    address              VARCHAR(255)                NOT NULL,
    city                 VARCHAR(100),
    state                VARCHAR(100),
    postal_code          VARCHAR(12),
    contact_phone        VARCHAR(20),
    contact_email        VARCHAR(150),
    declared_capacity    INTEGER,
    floor_count          INTEGER,
    operating_hours      VARCHAR(100),
    description          VARCHAR(1000),
    hold_timeout_seconds INTEGER                     NOT NULL,
    admin_name           VARCHAR(150)                NOT NULL,
    admin_username       VARCHAR(100)                NOT NULL,
    admin_password_hash  VARCHAR(255),
    invitation_id        UUID REFERENCES invitations (id),
    submitted_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    reviewed_by_user_id  UUID REFERENCES users (id),
    reviewed_at          TIMESTAMP(6) WITH TIME ZONE,
    review_note          VARCHAR(500),
    facility_id          UUID REFERENCES facilities (id),
    admin_user_id        UUID REFERENCES users (id)
);
CREATE INDEX IF NOT EXISTS idx_registration_status ON facility_registration_requests (status);
CREATE INDEX IF NOT EXISTS idx_registration_username ON facility_registration_requests (admin_username);

-- 6. Platform audit log (append-only) --------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS platform_audit_logs (
    id             UUID                        NOT NULL PRIMARY KEY,
    created_at     TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    actor_user_id  UUID,
    actor_username VARCHAR(100),
    actor_role     VARCHAR(20),
    action         VARCHAR(48)                 NOT NULL,
    entity_type    VARCHAR(40),
    entity_id      VARCHAR(64),
    facility_id    UUID,
    facility_name  VARCHAR(150),
    outcome        VARCHAR(10)                 NOT NULL,
    details        VARCHAR(2000),
    ip_address     VARCHAR(64)
);
CREATE INDEX IF NOT EXISTS idx_platform_audit_created ON platform_audit_logs (created_at);
CREATE INDEX IF NOT EXISTS idx_platform_audit_action ON platform_audit_logs (action);
CREATE INDEX IF NOT EXISTS idx_platform_audit_facility ON platform_audit_logs (facility_id);
CREATE INDEX IF NOT EXISTS idx_platform_audit_actor ON platform_audit_logs (actor_user_id);

CREATE OR REPLACE FUNCTION parkassist_reject_audit_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'platform_audit_logs is append-only';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_platform_audit_no_update ON platform_audit_logs;
CREATE TRIGGER trg_platform_audit_no_update
    BEFORE UPDATE OR DELETE ON platform_audit_logs
    FOR EACH ROW EXECUTE FUNCTION parkassist_reject_audit_change();
DROP TRIGGER IF EXISTS trg_platform_audit_no_truncate ON platform_audit_logs;
CREATE TRIGGER trg_platform_audit_no_truncate
    BEFORE TRUNCATE ON platform_audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION parkassist_reject_audit_change();

-- 7. Platform settings singleton --------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS platform_settings (
    id                              INTEGER                     NOT NULL PRIMARY KEY CHECK (id = 1),
    invitation_registration_enabled BOOLEAN                     NOT NULL,
    default_invitation_expiry_hours INTEGER                     NOT NULL,
    max_invitation_uses             INTEGER                     NOT NULL,
    support_email                   VARCHAR(150),
    super_admin_bootstrapped_at     TIMESTAMP(6) WITH TIME ZONE,
    updated_at                      TIMESTAMP(6) WITH TIME ZONE,
    updated_by_user_id              UUID
);

INSERT INTO platform_settings (id, invitation_registration_enabled, default_invitation_expiry_hours, max_invitation_uses,
                               super_admin_bootstrapped_at, updated_at)
SELECT 1, TRUE, 72, 25,
       CASE WHEN EXISTS (SELECT 1 FROM users WHERE role = 'SUPER_ADMIN') THEN CURRENT_TIMESTAMP ELSE NULL END,
       CURRENT_TIMESTAMP
ON CONFLICT (id) DO NOTHING;
