BEGIN;
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS administrator_name varchar(100);
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS contact_number varchar(32);
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS qualification varchar(160);
COMMIT;
