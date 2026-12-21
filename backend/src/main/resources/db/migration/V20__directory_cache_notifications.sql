-- Deliver directory invalidations only after the changing transaction commits.
CREATE FUNCTION notify_public_directory_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM pg_notify('carelink_directory_changed','');
    RETURN NULL;
END;
$$;
CREATE TRIGGER directory_hospitals AFTER INSERT OR UPDATE OR DELETE ON hospitals
    FOR EACH STATEMENT EXECUTE FUNCTION notify_public_directory_change();
CREATE TRIGGER directory_departments AFTER INSERT OR UPDATE OR DELETE ON departments
    FOR EACH STATEMENT EXECUTE FUNCTION notify_public_directory_change();
CREATE TRIGGER directory_doctors AFTER INSERT OR UPDATE OR DELETE ON doctor_profiles
    FOR EACH STATEMENT EXECUTE FUNCTION notify_public_directory_change();
CREATE TRIGGER directory_memberships AFTER INSERT OR UPDATE OR DELETE ON doctor_hospital_memberships
    FOR EACH STATEMENT EXECUTE FUNCTION notify_public_directory_change();
CREATE TRIGGER directory_slots AFTER INSERT OR UPDATE OR DELETE ON availability_slots
    FOR EACH STATEMENT EXECUTE FUNCTION notify_public_directory_change();
CREATE TRIGGER directory_holds AFTER INSERT OR UPDATE OR DELETE ON checkout_holds
    FOR EACH STATEMENT EXECUTE FUNCTION notify_public_directory_change();
CREATE TRIGGER directory_account_flags AFTER UPDATE OF active,is_verified,doctor_approved,hospital_id,role ON accounts
    FOR EACH STATEMENT EXECUTE FUNCTION notify_public_directory_change();
