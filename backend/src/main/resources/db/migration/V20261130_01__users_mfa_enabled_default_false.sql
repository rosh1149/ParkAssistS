-- MFA flag defaults to false. Idempotent: safe to re-run.

UPDATE users
SET mfa_enabled = FALSE
WHERE mfa_enabled IS NULL;

ALTER TABLE users
    ALTER COLUMN mfa_enabled SET DEFAULT FALSE,
    ALTER COLUMN mfa_enabled SET NOT NULL;
