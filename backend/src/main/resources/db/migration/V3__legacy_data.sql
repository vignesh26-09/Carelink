-- Import historical data without inventing hospital assignments, timestamps or consent.
-- Called once at migration and again at the Phase 4 cutover after stopping legacy writers.
CREATE FUNCTION legacy_json_array(value text) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE parsed jsonb;
BEGIN
    parsed := value::jsonb;
    IF jsonb_typeof(parsed) = 'array' THEN RETURN parsed; END IF;
    RETURN '[]'::jsonb;
EXCEPTION WHEN invalid_text_representation THEN RETURN '[]'::jsonb;
END;
$$;

CREATE PROCEDURE reconcile_legacy_domain()
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO migration_review(account_id,reason)
    SELECT id,'UNASSIGNED_ADMIN' FROM accounts WHERE role='CLINIC_ADMIN' AND NOT master_admin AND hospital_id IS NULL
    ON CONFLICT DO NOTHING;
    INSERT INTO migration_review(account_id,reason)
    SELECT id,'UNASSIGNED_DOCTOR' FROM accounts WHERE role='DOCTOR' AND hospital_id IS NULL
    ON CONFLICT DO NOTHING;

    INSERT INTO staff_profiles(account_id,hospital_id,full_name,phone,qualification)
    SELECT id,CASE WHEN master_admin THEN NULL ELSE hospital_id END,administrator_name,contact_number,qualification
    FROM accounts WHERE role='CLINIC_ADMIN'
    ON CONFLICT(account_id) DO UPDATE SET hospital_id=excluded.hospital_id,full_name=excluded.full_name,
        phone=excluded.phone,qualification=excluded.qualification;
    INSERT INTO emergency_contacts(patient_id,phone,legacy_patient_id)
    SELECT id,emergency_contact,id FROM patient_profiles WHERE nullif(trim(emergency_contact),'') IS NOT NULL
    ON CONFLICT(legacy_patient_id) DO UPDATE SET phone=excluded.phone;

    INSERT INTO specialties(name)
    SELECT DISTINCT trim(specialization)::citext FROM doctor_profiles WHERE trim(specialization)<>''
    ON CONFLICT DO NOTHING;
    INSERT INTO departments(hospital_id,specialty_id,name)
    SELECT DISTINCT a.hospital_id,s.id,s.name FROM doctor_profiles d
    JOIN accounts a ON a.id=d.account_id JOIN specialties s ON s.name=trim(d.specialization)::citext
    WHERE a.hospital_id IS NOT NULL ON CONFLICT DO NOTHING;
    INSERT INTO doctor_hospital_memberships(doctor_id,hospital_id,department_id,status,fee,approved_by,approved_at)
    SELECT d.id,a.hospital_id,dep.id,
        CASE WHEN a.doctor_approved AND NOT a.active THEN 'SUSPENDED'
             WHEN a.doctor_approved THEN 'APPROVED' ELSE 'PENDING' END,
        d.consultation_fee,d.approved_by_account_id,d.approved_at
    FROM doctor_profiles d JOIN accounts a ON a.id=d.account_id
    LEFT JOIN departments dep ON dep.hospital_id=a.hospital_id AND dep.name=trim(d.specialization)::citext
    WHERE a.hospital_id IS NOT NULL
    ON CONFLICT(doctor_id,hospital_id) DO UPDATE SET department_id=excluded.department_id,
        status=excluded.status,fee=excluded.fee,approved_by=excluded.approved_by,approved_at=excluded.approved_at;

    INSERT INTO slots(membership_id,hospital_id,starts_at,ends_at,status,legacy_slot_id)
    SELECT m.id,m.hospital_id,s.start_time AT TIME ZONE 'UTC',s.end_time AT TIME ZONE 'UTC',
        CASE WHEN s.withdrawn THEN 'WITHDRAWN' WHEN s.booked THEN 'BOOKED' ELSE 'OPEN' END,s.id
    FROM availability_slots s JOIN doctor_profiles d ON d.id=s.doctor_id
    JOIN accounts a ON a.id=d.account_id
    JOIN doctor_hospital_memberships m ON m.doctor_id=d.id AND m.hospital_id=a.hospital_id
    ON CONFLICT(legacy_slot_id) DO UPDATE SET starts_at=excluded.starts_at,ends_at=excluded.ends_at,
        status=excluded.status,membership_id=excluded.membership_id,hospital_id=excluded.hospital_id;
    UPDATE appointments a SET starts_at=s.start_time AT TIME ZONE 'UTC',
        consultation_fee_snapshot=coalesce(a.consultation_fee_snapshot,
            (SELECT ci.doctor_fee FROM care_invoices ci WHERE ci.appointment_id=a.id))
    FROM availability_slots s WHERE a.slot_id=s.id;
    UPDATE appointments a SET hospital_id=s.hospital_id,membership_id=s.membership_id,target_slot_id=s.id
    FROM slots s WHERE a.slot_id=s.legacy_slot_id;

    INSERT INTO consultations(appointment_id,hospital_id,diagnosis)
    SELECT a.id,a.hospital_id,coalesce(p.diagnosis,a.diagnosis)
    FROM appointments a LEFT JOIN prescriptions p ON p.appointment_id=a.id
    WHERE a.status IN ('IN_PROGRESS','COMPLETED') OR p.id IS NOT NULL OR a.diagnosis IS NOT NULL
    ON CONFLICT(appointment_id) DO UPDATE SET hospital_id=excluded.hospital_id,diagnosis=excluded.diagnosis;
    INSERT INTO prescriptions(appointment_id,diagnosis,medications_json,dispensed,consultation_id,hospital_id)
    SELECT a.id,coalesce(a.diagnosis,''),coalesce(ci.items_json,a.medications,'[]'),false,c.id,a.hospital_id
    FROM appointments a JOIN consultations c ON c.appointment_id=a.id
    LEFT JOIN care_invoices ci ON ci.appointment_id=a.id
    WHERE ci.id IS NOT NULL OR nullif(trim(a.medications),'') IS NOT NULL
    ON CONFLICT(appointment_id) DO UPDATE SET consultation_id=excluded.consultation_id,hospital_id=excluded.hospital_id;
    UPDATE prescriptions p SET consultation_id=c.id,hospital_id=c.hospital_id
    FROM consultations c WHERE p.appointment_id=c.appointment_id;

    INSERT INTO prescription_items(prescription_id,hospital_id,medicine,dose,frequency,instructions,legacy_position)
    SELECT p.id,p.hospital_id,CASE WHEN jsonb_typeof(item)='string' THEN item#>>'{}' ELSE item->>'name' END,
        nullif(concat_ws(' / ',item->>'morningDose',item->>'afternoonDose',item->>'nightDose'),''),
        item->>'mealTiming',item->>'instructions',ordinality::integer
    FROM prescriptions p CROSS JOIN LATERAL jsonb_array_elements(legacy_json_array(p.medications_json)) WITH ORDINALITY AS x(item,ordinality)
    WHERE nullif(trim(CASE WHEN jsonb_typeof(item)='string' THEN item#>>'{}' ELSE item->>'name' END),'') IS NOT NULL
    ON CONFLICT(prescription_id,legacy_position) DO UPDATE SET medicine=excluded.medicine,dose=excluded.dose,
        frequency=excluded.frequency,instructions=excluded.instructions,hospital_id=excluded.hospital_id;
    INSERT INTO prescription_items(prescription_id,hospital_id,medicine,legacy_position)
    SELECT p.id,p.hospital_id,trim(value),ordinality::integer
    FROM prescriptions p JOIN appointments a ON a.id=p.appointment_id
    CROSS JOIN LATERAL regexp_split_to_table(a.medications,',') WITH ORDINALITY AS x(value,ordinality)
    WHERE jsonb_array_length(legacy_json_array(p.medications_json))=0
      AND a.medications NOT LIKE '[%' AND trim(value) <> ''
    ON CONFLICT(prescription_id,legacy_position) DO NOTHING;

    INSERT INTO invoices(appointment_id,hospital_id,number,status,subtotal,tax,total,issued_at,accepted_at,paid_at,legacy_invoice_id)
    SELECT ci.appointment_id,a.hospital_id,'LEGACY-'||ci.id,
        CASE WHEN ci.status='DEMO_PAID' THEN 'PAID' ELSE ci.status END,
        ci.total,0,ci.total,ci.issued_at AT TIME ZONE 'UTC',ci.accepted_at AT TIME ZONE 'UTC',ci.paid_at AT TIME ZONE 'UTC',ci.id
    FROM care_invoices ci JOIN appointments a ON a.id=ci.appointment_id
    ON CONFLICT(legacy_invoice_id) DO UPDATE SET hospital_id=excluded.hospital_id,status=excluded.status,
        subtotal=excluded.subtotal,total=excluded.total,accepted_at=excluded.accepted_at,paid_at=excluded.paid_at;
    INSERT INTO invoice_lines(invoice_id,hospital_id,description,quantity,unit_price,legacy_position)
    SELECT i.id,i.hospital_id,'Consultation',1,ci.doctor_fee,0 FROM invoices i JOIN care_invoices ci ON ci.id=i.legacy_invoice_id
    ON CONFLICT(invoice_id,legacy_position) DO UPDATE SET hospital_id=excluded.hospital_id,unit_price=excluded.unit_price;
    INSERT INTO invoice_lines(invoice_id,hospital_id,description,quantity,unit_price,legacy_position)
    SELECT i.id,i.hospital_id,item->>'name',(item->>'quantity')::numeric,(item->>'unitPrice')::numeric,ordinality::integer
    FROM invoices i JOIN care_invoices ci ON ci.id=i.legacy_invoice_id
    CROSS JOIN LATERAL jsonb_array_elements(legacy_json_array(ci.items_json)) WITH ORDINALITY AS x(item,ordinality)
    WHERE nullif(item->>'name','') IS NOT NULL AND jsonb_typeof(item->'quantity')='number'
        AND jsonb_typeof(item->'unitPrice')='number' AND (item->>'quantity')::numeric > 0
    ON CONFLICT(invoice_id,legacy_position) DO NOTHING;
    INSERT INTO payments(invoice_id,hospital_id,status,amount,gateway,idempotency_key,created_at)
    SELECT i.id,i.hospital_id,'SUCCEEDED',i.total,'simulated','legacy-demo-'||ci.id,
        coalesce(i.paid_at,i.issued_at) FROM invoices i JOIN care_invoices ci ON ci.id=i.legacy_invoice_id
    WHERE ci.status='DEMO_PAID' ON CONFLICT(idempotency_key) DO NOTHING;

    INSERT INTO documents(owner_id,hospital_id,kind,storage_key,size_bytes,content_type,checksum,legacy_certificate_account_id)
    SELECT c.account_id,a.hospital_id,'CERTIFICATE','legacy-certificates/'||c.account_id,
        octet_length(c.content),c.media_type,encode(sha256(c.content),'hex'),c.account_id
    FROM doctor_certificates c JOIN accounts a ON a.id=c.account_id
    ON CONFLICT(legacy_certificate_account_id) DO UPDATE SET hospital_id=excluded.hospital_id,
        size_bytes=excluded.size_bytes,content_type=excluded.content_type,checksum=excluded.checksum;

    INSERT INTO outbox_events(recipient_id,hospital_id,template,payload,attempts,next_attempt_at,legacy_pending_email_id)
    SELECT a.id,a.hospital_id,p.event,jsonb_build_object('recipient',p.recipient),p.attempts,p.send_after,p.id
    FROM pending_emails p LEFT JOIN accounts a ON a.email=p.recipient::citext
    ON CONFLICT(legacy_pending_email_id) DO UPDATE SET attempts=excluded.attempts,next_attempt_at=excluded.next_attempt_at;
    -- The legacy worker may have delivered a message since the previous reconciliation.
    UPDATE outbox_events o SET status='SENT' WHERE o.legacy_pending_email_id IS NOT NULL
        AND NOT EXISTS (SELECT 1 FROM pending_emails p WHERE p.id=o.legacy_pending_email_id);
END;
$$;

-- Preserve the legacy directory installed by the former manual SQL script.
INSERT INTO hospitals(id,name,place,focus,address) VALUES
    ('harbor','Harbor Health Centre','Adyar, Chennai','Heart & skin care','Adyar, Chennai'),
    ('lakeside','Lakeside General','Velachery, Chennai','Everyday family care','Velachery, Chennai'),
    ('northstar','Northstar Women''s Clinic','Anna Nagar, Chennai','Women''s health','Anna Nagar, Chennai')
ON CONFLICT (id) DO NOTHING;

CALL reconcile_legacy_domain();
