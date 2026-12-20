BEGIN;

CREATE TABLE IF NOT EXISTS hospitals (
    id varchar(255) PRIMARY KEY,
    name varchar(255) NOT NULL,
    place varchar(255) NOT NULL,
    focus varchar(255) NOT NULL
);

INSERT INTO hospitals (id, name, place, focus) VALUES
    ('harbor', 'Harbor Health Centre', 'Adyar, Chennai', 'Heart & skin care'),
    ('lakeside', 'Lakeside General', 'Velachery, Chennai', 'Everyday family care'),
    ('northstar', 'Northstar Women’s Clinic', 'Anna Nagar, Chennai', 'Women’s health')
ON CONFLICT (id) DO NOTHING;

ALTER TABLE accounts ADD COLUMN IF NOT EXISTS hospital_id varchar(255) REFERENCES hospitals(id);
CREATE INDEX IF NOT EXISTS idx_accounts_hospital_approval ON accounts (hospital_id, is_verified)
    WHERE role = 'DOCTOR' AND active AND NOT doctor_approved;

ALTER TABLE doctor_profiles ADD COLUMN IF NOT EXISTS registration_number varchar(255);
ALTER TABLE doctor_profiles ADD COLUMN IF NOT EXISTS approved_by_account_id bigint;
ALTER TABLE doctor_profiles ADD COLUMN IF NOT EXISTS approved_at timestamp(6) with time zone;

CREATE TABLE IF NOT EXISTS doctor_certificates (
    account_id bigint PRIMARY KEY REFERENCES accounts(id),
    media_type varchar(255) NOT NULL,
    content bytea NOT NULL
);

COMMIT;
