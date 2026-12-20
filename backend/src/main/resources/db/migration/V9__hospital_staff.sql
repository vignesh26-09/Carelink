ALTER TABLE accounts DROP CONSTRAINT accounts_role_check;
ALTER TABLE accounts ADD CONSTRAINT accounts_role_check CHECK(role IN ('PATIENT','DOCTOR','CLINIC_ADMIN','STAFF'));
ALTER TABLE accounts ADD CONSTRAINT staff_hospital_required CHECK(role<>'STAFF' OR hospital_id IS NOT NULL);
