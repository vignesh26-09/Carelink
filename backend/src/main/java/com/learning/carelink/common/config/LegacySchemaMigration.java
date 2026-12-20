package com.learning.carelink.common.config;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Explicitly adopt only the known, complete legacy schema. */
@Configuration(proxyBeanMethods = false)
public class LegacySchemaMigration {
    private static final Map<String, Set<String>> LEGACY_COLUMNS = Map.ofEntries(
            Map.entry("account_email_codes", Set.of("id", "account_id", "attempts", "digest", "issued_at", "link_digest", "purpose", "requests", "window_started_at")),
            Map.entry("accounts", Set.of("id", "active", "email", "otp_attempts", "otp_code", "otp_expires_at", "otp_request_count", "otp_window_started_at", "password_hash", "password_revision", "role", "is_verified", "doctor_approved", "master_admin", "google_subject", "hospital_id", "administrator_name", "contact_number", "qualification")),
            Map.entry("appointments", Set.of("id", "consultation_fee_snapshot", "diagnosis", "medications", "reason_for_visit", "status", "doctor_id", "patient_id", "slot_id")),
            Map.entry("availability_slots", Set.of("id", "booked", "end_time", "start_time", "withdrawn", "doctor_id")),
            Map.entry("care_invoices", Set.of("id", "accepted_at", "delivery_status", "doctor_fee", "in_person_required", "issued_at", "items_json", "medicine_total", "outcome", "paid_at", "referral_note", "status", "total", "appointment_id")),
            Map.entry("doctor_certificates", Set.of("account_id", "media_type", "content")),
            Map.entry("doctor_profiles", Set.of("id", "consultation_fee", "full_name", "specialization", "years_of_experience", "account_id", "registration_number", "approved_by_account_id", "approved_at")),
            Map.entry("hospitals", Set.of("id", "name", "place", "focus")),
            Map.entry("patient_profiles", Set.of("id", "blood_group", "emergency_contact", "full_name", "account_id")),
            Map.entry("pending_emails", Set.of("id", "recipient", "event", "send_after", "attempts")),
            Map.entry("prescriptions", Set.of("id", "diagnosis", "dispensed", "medications_json", "appointment_id"))
    );

    @Bean
    V14__Encrypt_sensitive_fields encryptSensitiveFields(CarelinkProperties properties) {
        return new V14__Encrypt_sensitive_fields(new com.learning.carelink.common.security.DataCipher(properties));
    }

    @Bean
    FlywayMigrationStrategy migrationStrategy(CarelinkProperties properties) {
        return flyway -> migrate(flyway, properties.migration().adoptLegacySchema());
    }

    public static void migrate(Flyway flyway, boolean adoptLegacySchema) {
        if (adoptLegacySchema && flyway.info().current() == null) {
            try (Connection connection = flyway.getConfiguration().getDataSource().getConnection()) {
                Map<String, Set<String>> actual = readColumns(connection);
                if (!actual.isEmpty()) {
                    if (!actual.equals(LEGACY_COLUMNS)) {
                        throw new IllegalStateException("Legacy database does not match the supported baseline; review the schema before adopting it.");
                    }
                    flyway.baseline();
                }
            } catch (SQLException ex) {
                throw new IllegalStateException("Could not inspect the legacy database schema", ex);
            }
        }
        flyway.migrate();
    }

    private static Map<String, Set<String>> readColumns(Connection connection) throws SQLException {
        Map<String, Set<String>> tables = new HashMap<>();
        try (var statement = connection.prepareStatement("""
            SELECT c.table_name, c.column_name
            FROM information_schema.columns c JOIN information_schema.tables t
              ON t.table_schema=c.table_schema AND t.table_name=c.table_name
            WHERE c.table_schema=current_schema() AND t.table_type='BASE TABLE'
            """); var rows = statement.executeQuery()) {
            while (rows.next()) {
                tables.computeIfAbsent(rows.getString(1), name -> new HashSet<>()).add(rows.getString(2));
            }
        }
        return tables;
    }
}
