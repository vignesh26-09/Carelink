ALTER TABLE appointments ADD COLUMN requested_at timestamptz;
ALTER TABLE appointments ALTER COLUMN requested_at SET DEFAULT now();
CREATE INDEX appointment_confirmation_deadline_idx ON appointments(requested_at)
    WHERE status IN ('PENDING','REQUESTED') AND requested_at IS NOT NULL;
CREATE TABLE shedlock (
    name varchar(64) PRIMARY KEY,
    lock_until timestamp(3) NOT NULL,
    locked_at timestamp(3) NOT NULL,
    locked_by varchar(255) NOT NULL
);
