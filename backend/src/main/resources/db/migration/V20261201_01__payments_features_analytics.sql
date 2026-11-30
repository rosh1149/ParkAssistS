-- ParkAssist: payment configuration, bank-transfer verification, exit overrides,
-- location-aware parking features and analytics indexes.
--
-- Safe for existing databases: only adds tables, nullable columns, indexes and widened CHECK constraints.
-- No existing row is updated or deleted. Idempotent: can be re-run.
-- Apply once with:  psql -h localhost -U postgres -d parkassist -f V20261201_01__payments_features_analytics.sql

BEGIN;

-- 1. Payments: bank transfer method, verification workflow, operator attribution --------------------------
ALTER TABLE payments ADD COLUMN IF NOT EXISTS transaction_reference VARCHAR(64);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS recorded_by_user_id UUID;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS verified_by_user_id UUID;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS verified_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS verification_note VARCHAR(255);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_payments_recorded_by') THEN
        ALTER TABLE payments ADD CONSTRAINT fk_payments_recorded_by FOREIGN KEY (recorded_by_user_id) REFERENCES users (id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_payments_verified_by') THEN
        ALTER TABLE payments ADD CONSTRAINT fk_payments_verified_by FOREIGN KEY (verified_by_user_id) REFERENCES users (id);
    END IF;
END $$;

ALTER TABLE payments DROP CONSTRAINT IF EXISTS payments_payment_method_check;
ALTER TABLE payments ADD CONSTRAINT payments_payment_method_check
    CHECK (payment_method IN ('CASH', 'UPI', 'CARD', 'OTHER', 'BANK_TRANSFER'));

CREATE INDEX IF NOT EXISTS idx_payment_session ON payments (session_id);
CREATE INDEX IF NOT EXISTS idx_payment_time ON payments (payment_time);

-- 2. Audit action types --------------------------------------------------------------------------------------
ALTER TABLE audit_logs DROP CONSTRAINT IF EXISTS audit_logs_action_type_check;
ALTER TABLE audit_logs ADD CONSTRAINT audit_logs_action_type_check
    CHECK (action_type IN ('ENTRY_CREATED', 'ENTRY_DENIED', 'TICKET_ISSUED', 'MANUAL_OVERRIDE', 'STATUS_CHANGED',
                           'PAYMENT_RECORDED', 'EXIT_COMPLETED', 'SLOT_BLOCKED', 'ADMIN_BOOTSTRAPPED',
                           'PAYMENT_PENDING', 'PAYMENT_VERIFIED', 'PAYMENT_REJECTED', 'EXIT_OVERRIDE', 'EXIT_DENIED',
                           'PAYMENT_CONFIG_UPDATED', 'FEATURE_CREATED', 'FEATURE_UPDATED', 'FEATURE_DELETED'));

-- 3. Parking sessions: frozen final charge and audited exit overrides ---------------------------------------
ALTER TABLE parking_sessions ADD COLUMN IF NOT EXISTS final_charge NUMERIC(12, 2);
ALTER TABLE parking_sessions ADD COLUMN IF NOT EXISTS waived_amount NUMERIC(12, 2);
ALTER TABLE parking_sessions ADD COLUMN IF NOT EXISTS exit_override_reason VARCHAR(500);
CREATE INDEX IF NOT EXISTS idx_session_facility_entry ON parking_sessions (facility_id, entry_time);
CREATE INDEX IF NOT EXISTS idx_session_facility_status ON parking_sessions (facility_id, status);

-- 4. Facility payment-method configuration -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS facility_payment_methods (
    id                       UUID         NOT NULL PRIMARY KEY,
    facility_id              UUID         NOT NULL REFERENCES facilities (id),
    payment_method           VARCHAR(16)  NOT NULL
        CONSTRAINT facility_payment_methods_payment_method_check
            CHECK (payment_method IN ('CASH', 'UPI', 'CARD', 'OTHER', 'BANK_TRANSFER')),
    enabled                  BOOLEAN      NOT NULL,
    display_label            VARCHAR(60),
    instructions             VARCHAR(500),
    account_holder_name      VARCHAR(120),
    account_number_encrypted VARCHAR(512),
    account_number_last4     VARCHAR(4),
    bank_name                VARCHAR(120),
    ifsc_code                VARCHAR(11),
    branch_name              VARCHAR(120),
    upi_id                   VARCHAR(100),
    updated_at               TIMESTAMP(6) WITH TIME ZONE,
    updated_by_user_id       UUID REFERENCES users (id),
    CONSTRAINT uk_facility_payment_method UNIQUE (facility_id, payment_method)
);

-- 5. Parking features: category, description, status, configuration -----------------------------------------
ALTER TABLE parking_features ADD COLUMN IF NOT EXISTS category VARCHAR(32);
ALTER TABLE parking_features ADD COLUMN IF NOT EXISTS description VARCHAR(500);
ALTER TABLE parking_features ADD COLUMN IF NOT EXISTS status VARCHAR(16);
ALTER TABLE parking_features ADD COLUMN IF NOT EXISTS attributes_json TEXT;
ALTER TABLE parking_features ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP(6) WITH TIME ZONE;

ALTER TABLE parking_features DROP CONSTRAINT IF EXISTS parking_features_category_check;
ALTER TABLE parking_features ADD CONSTRAINT parking_features_category_check
    CHECK (category IN ('EV_CHARGING', 'ACCESSIBLE_PARKING', 'COVERED_PARKING', 'SECURITY_CAMERA', 'ELEVATOR',
                        'RESTROOM', 'CAR_WASH', 'VALET', 'OTHER'));
ALTER TABLE parking_features DROP CONSTRAINT IF EXISTS parking_features_status_check;
ALTER TABLE parking_features ADD CONSTRAINT parking_features_status_check
    CHECK (status IN ('ACTIVE', 'MAINTENANCE', 'INACTIVE'));

-- 6. Physical locations of features (multiple per feature) ---------------------------------------------------
CREATE TABLE IF NOT EXISTS feature_locations (
    id              UUID        NOT NULL PRIMARY KEY,
    feature_id      UUID        NOT NULL REFERENCES parking_features (id),
    area_id         UUID REFERENCES parking_areas (id),
    identifier      VARCHAR(40),
    floor_level     VARCHAR(40),
    zone            VARCHAR(60),
    slot_reference  VARCHAR(60),
    description     VARCHAR(255),
    status          VARCHAR(16) NOT NULL
        CONSTRAINT feature_locations_status_check CHECK (status IN ('AVAILABLE', 'IN_USE', 'OUT_OF_SERVICE')),
    attributes_json TEXT,
    sort_order      INTEGER     NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_feature_location_feature ON feature_locations (feature_id);

COMMIT;
