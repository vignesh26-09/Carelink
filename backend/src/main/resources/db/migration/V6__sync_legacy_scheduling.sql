-- Keep the normalized scheduling records synchronized while the existing API writes legacy tables.
CREATE FUNCTION sync_doctor_membership(profile_id bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE doctor record;
DECLARE department bigint;
DECLARE specialty bigint;
BEGIN
    SELECT d.*,a.hospital_id,a.active,a.is_verified,a.doctor_approved INTO doctor
    FROM doctor_profiles d JOIN accounts a ON a.id=d.account_id WHERE d.id=profile_id;
    IF NOT FOUND OR doctor.hospital_id IS NULL THEN RETURN; END IF;
    INSERT INTO specialties(name) VALUES(trim(doctor.specialization)) ON CONFLICT DO NOTHING;
    SELECT id INTO specialty FROM specialties WHERE name=trim(doctor.specialization)::citext;
    INSERT INTO departments(hospital_id,specialty_id,name) VALUES(doctor.hospital_id,specialty,trim(doctor.specialization))
    ON CONFLICT DO NOTHING;
    SELECT id INTO department FROM departments WHERE hospital_id=doctor.hospital_id AND name=trim(doctor.specialization)::citext;
    INSERT INTO doctor_hospital_memberships(doctor_id,hospital_id,department_id,status,fee,approved_by,approved_at)
    VALUES(doctor.id,doctor.hospital_id,department,
        CASE WHEN doctor.doctor_approved AND NOT doctor.active THEN 'SUSPENDED'
             WHEN doctor.doctor_approved AND doctor.is_verified THEN 'APPROVED' ELSE 'PENDING' END,
        doctor.consultation_fee,doctor.approved_by_account_id,doctor.approved_at)
    ON CONFLICT(doctor_id,hospital_id) DO UPDATE SET department_id=excluded.department_id,
        status=CASE WHEN doctor_hospital_memberships.status IN ('REJECTED','SUSPENDED') AND excluded.status='PENDING'
            THEN doctor_hospital_memberships.status ELSE excluded.status END,
        rejection_reason=CASE WHEN excluded.status='APPROVED' THEN NULL ELSE doctor_hospital_memberships.rejection_reason END,
        fee=excluded.fee,approved_by=excluded.approved_by,approved_at=excluded.approved_at;
END;
$$;
CREATE FUNCTION sync_doctor_profile_membership() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM sync_doctor_membership(NEW.id);
    RETURN NEW;
END;
$$;
CREATE TRIGGER doctor_profile_membership_sync AFTER INSERT OR UPDATE ON doctor_profiles
FOR EACH ROW EXECUTE FUNCTION sync_doctor_profile_membership();

CREATE FUNCTION sync_account_membership() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE profile_id bigint;
BEGIN
    IF NEW.role='DOCTOR' THEN
        SELECT id INTO profile_id FROM doctor_profiles WHERE account_id=NEW.id;
        IF profile_id IS NOT NULL THEN
            UPDATE doctor_hospital_memberships SET status='SUSPENDED'
            WHERE doctor_id=profile_id AND hospital_id IS DISTINCT FROM NEW.hospital_id;
            PERFORM sync_doctor_membership(profile_id);
        END IF;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER account_membership_sync AFTER UPDATE OF hospital_id,active,is_verified,doctor_approved ON accounts
FOR EACH ROW EXECUTE FUNCTION sync_account_membership();

CREATE FUNCTION sync_legacy_slot() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE membership record;
BEGIN
    IF EXISTS (SELECT 1 FROM slots WHERE legacy_slot_id=NEW.id) THEN
        UPDATE slots SET starts_at=NEW.start_time AT TIME ZONE 'UTC',ends_at=NEW.end_time AT TIME ZONE 'UTC',
            status=CASE WHEN NEW.withdrawn THEN 'WITHDRAWN' WHEN NEW.booked THEN 'BOOKED' ELSE 'OPEN' END
        WHERE legacy_slot_id=NEW.id;
        RETURN NEW;
    END IF;
    SELECT m.id,m.hospital_id INTO membership FROM doctor_hospital_memberships m
    JOIN doctor_profiles d ON d.id=m.doctor_id JOIN accounts a ON a.id=d.account_id
    WHERE d.id=NEW.doctor_id AND m.hospital_id=a.hospital_id;
    IF FOUND THEN
        INSERT INTO slots(membership_id,hospital_id,starts_at,ends_at,status,legacy_slot_id)
        VALUES(membership.id,membership.hospital_id,NEW.start_time AT TIME ZONE 'UTC',NEW.end_time AT TIME ZONE 'UTC',
            CASE WHEN NEW.withdrawn THEN 'WITHDRAWN' WHEN NEW.booked THEN 'BOOKED' ELSE 'OPEN' END,NEW.id);
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER legacy_slot_sync AFTER INSERT OR UPDATE ON availability_slots
FOR EACH ROW EXECUTE FUNCTION sync_legacy_slot();

CREATE FUNCTION set_appointment_scope() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT s.start_time AT TIME ZONE 'UTC' INTO NEW.starts_at FROM availability_slots s WHERE s.id=NEW.slot_id;
    SELECT s.hospital_id,s.membership_id,s.id INTO NEW.hospital_id,NEW.membership_id,NEW.target_slot_id
    FROM slots s WHERE s.legacy_slot_id=NEW.slot_id;
    RETURN NEW;
END;
$$;
CREATE TRIGGER appointment_scope_sync BEFORE INSERT OR UPDATE OF slot_id ON appointments
FOR EACH ROW EXECUTE FUNCTION set_appointment_scope();
