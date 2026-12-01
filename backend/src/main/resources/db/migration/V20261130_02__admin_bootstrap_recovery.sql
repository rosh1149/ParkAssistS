-- One-time administrator recovery support. Idempotent: safe to re-run.

CREATE TABLE IF NOT EXISTS admin_bootstrap_state (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    completed_at TIMESTAMPTZ
);

INSERT INTO admin_bootstrap_state (id, completed_at)
SELECT 1, CASE WHEN EXISTS (SELECT 1 FROM users WHERE role = 'ADMIN')
               THEN CURRENT_TIMESTAMP ELSE NULL END
ON CONFLICT (id) DO NOTHING;

ALTER TABLE audit_logs
    ALTER COLUMN staff_id DROP NOT NULL;

ALTER TABLE audit_logs DROP CONSTRAINT IF EXISTS ck_audit_logs_bootstrap_actor;
ALTER TABLE audit_logs
    ADD CONSTRAINT ck_audit_logs_bootstrap_actor
    CHECK (
        (action_type = 'ADMIN_BOOTSTRAPPED' AND staff_id IS NULL)
        OR
        (action_type <> 'ADMIN_BOOTSTRAPPED' AND staff_id IS NOT NULL)
    );
