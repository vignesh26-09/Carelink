BEGIN;

-- Preserve access for accounts that were already provisioned before verification was introduced.
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS is_verified boolean NOT NULL DEFAULT true;
ALTER TABLE accounts ALTER COLUMN is_verified SET DEFAULT false;
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS otp_code varchar(64);
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS otp_expires_at timestamp(6) with time zone;
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS otp_attempts integer NOT NULL DEFAULT 0;
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS otp_request_count integer NOT NULL DEFAULT 0;
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS otp_window_started_at timestamp(6) with time zone;

COMMIT;
