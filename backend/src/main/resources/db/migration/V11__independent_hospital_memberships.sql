-- Explicit membership scope for every newly generated hospital slot.
ALTER TABLE availability_slots ADD COLUMN membership_id bigint REFERENCES doctor_hospital_memberships(id);
UPDATE availability_slots l SET membership_id=s.membership_id FROM slots s WHERE s.legacy_slot_id=l.id;
CREATE INDEX legacy_slots_membership_start_idx ON availability_slots(membership_id,start_time);

-- The account's approval flag is the aggregate sign-in gate, while membership state is reviewed independently.
CREATE OR REPLACE FUNCTION sync_doctor_membership(profile_id bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE doctor record;
DECLARE department bigint;
DECLARE specialty bigint;
BEGIN
    SELECT d.*,a.hospital_id,a.active,a.is_verified,a.doctor_approved INTO doctor
    FROM doctor_profiles d JOIN accounts a ON a.id=d.account_id WHERE d.id=profile_id;
    IF NOT FOUND OR doctor.hospital_id IS NULL THEN RETURN; END IF;
    INSERT INTO specialties(name) VALUES(trim(doctor.specialization)) ON CONFLICT DO NOTHING;
    SELECT id INTO specialty FROM specialties WHERE name=trim(doctor.specialization)::citext;
    INSERT INTO departments(hospital_id,specialty_id,name) VALUES(doctor.hospital_id,specialty,trim(doctor.specialization)) ON CONFLICT DO NOTHING;
    SELECT id INTO department FROM departments WHERE hospital_id=doctor.hospital_id AND name=trim(doctor.specialization)::citext;
    INSERT INTO doctor_hospital_memberships(doctor_id,hospital_id,department_id,status,fee,approved_by,approved_at)
    VALUES(doctor.id,doctor.hospital_id,department,
        CASE WHEN doctor.doctor_approved AND NOT doctor.active THEN 'SUSPENDED'
             WHEN doctor.doctor_approved AND doctor.is_verified THEN 'APPROVED' ELSE 'PENDING' END,
        doctor.consultation_fee,doctor.approved_by_account_id,doctor.approved_at)
    ON CONFLICT(doctor_id,hospital_id) DO UPDATE SET department_id=excluded.department_id,fee=excluded.fee;
END;
$$;

CREATE OR REPLACE FUNCTION sync_account_membership() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE profile_id bigint;
BEGIN
    IF NEW.role='DOCTOR' THEN
        SELECT id INTO profile_id FROM doctor_profiles WHERE account_id=NEW.id;
        IF profile_id IS NOT NULL THEN PERFORM sync_doctor_membership(profile_id); END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE FUNCTION resolve_legacy_slot_membership() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.membership_id IS NULL THEN
        SELECT m.id INTO NEW.membership_id FROM doctor_hospital_memberships m
        JOIN doctor_profiles d ON d.id=m.doctor_id JOIN accounts a ON a.id=d.account_id
        WHERE d.id=NEW.doctor_id AND m.hospital_id=a.hospital_id;
    END IF;
    IF NEW.membership_id IS NOT NULL AND NOT EXISTS(
        SELECT 1 FROM doctor_hospital_memberships WHERE id=NEW.membership_id AND doctor_id=NEW.doctor_id
    ) THEN RAISE EXCEPTION 'Slot membership belongs to another doctor'; END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER legacy_slot_membership BEFORE INSERT ON availability_slots
FOR EACH ROW EXECUTE FUNCTION resolve_legacy_slot_membership();

CREATE OR REPLACE FUNCTION sync_legacy_slot() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE membership record;
BEGIN
    IF EXISTS (SELECT 1 FROM slots WHERE legacy_slot_id=NEW.id) THEN
        UPDATE slots SET starts_at=NEW.start_time AT TIME ZONE 'UTC',ends_at=NEW.end_time AT TIME ZONE 'UTC',
            status=CASE WHEN NEW.withdrawn THEN 'WITHDRAWN' WHEN NEW.booked THEN 'BOOKED'
                WHEN status='HELD' AND held_until>now() THEN 'HELD' ELSE 'OPEN' END
        WHERE legacy_slot_id=NEW.id;
        RETURN NEW;
    END IF;
    SELECT m.id,m.hospital_id INTO membership FROM doctor_hospital_memberships m
    WHERE m.id=NEW.membership_id AND m.doctor_id=NEW.doctor_id;
    IF FOUND THEN
        INSERT INTO slots(membership_id,hospital_id,starts_at,ends_at,status,legacy_slot_id)
        VALUES(membership.id,membership.hospital_id,NEW.start_time AT TIME ZONE 'UTC',NEW.end_time AT TIME ZONE 'UTC',
            CASE WHEN NEW.withdrawn THEN 'WITHDRAWN' WHEN NEW.booked THEN 'BOOKED' ELSE 'OPEN' END,NEW.id);
    END IF;
    RETURN NEW;
END;
$$;

ALTER TABLE appointments ADD COLUMN cancelled_at timestamptz,
    ADD COLUMN cancellation_policy varchar(32) CHECK(cancellation_policy IN ('PATIENT_FREE','PATIENT_LATE','DOCTOR_CANCELLED','RESCHEDULED'));
