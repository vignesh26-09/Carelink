BEGIN;

ALTER TABLE accounts ADD COLUMN IF NOT EXISTS google_subject varchar(255);
CREATE UNIQUE INDEX IF NOT EXISTS idx_accounts_google_subject ON accounts(google_subject);

COMMIT;
