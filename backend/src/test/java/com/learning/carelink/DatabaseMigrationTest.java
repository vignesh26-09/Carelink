package com.learning.carelink;

import com.learning.carelink.hospital.domain.Hospital;

import com.learning.carelink.common.config.LegacySchemaMigration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.*;

class DatabaseMigrationTest {
    @Test
    void freshDatabaseRunsEveryMigration() {
        try (var postgres = new PostgreSQLContainer<>("postgres:16.11")) {
            postgres.start();
            var flyway = flyway(postgres);
            LegacySchemaMigration.migrate(flyway, false);
            assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("19");
            JdbcTemplate sql = jdbc(postgres);
            assertThat(count(sql, "select count(*) from hospitals")).isEqualTo(3);
            assertThat(count(sql, "select count(*) from accounts")).isZero();
            assertThat(sql.queryForObject("select data_type from information_schema.columns where table_name='accounts' and column_name='public_id'", String.class)).isEqualTo("uuid");
            assertThat(sql.queryForObject("select udt_name from information_schema.columns where table_name='accounts' and column_name='email'", String.class)).isEqualTo("citext");
            flyway.validate();
        }
    }

    @Test
    void upgradesUnversionedLegacySchemaWithoutLosingData() {
        try (var postgres = new PostgreSQLContainer<>("postgres:16.11")) {
            postgres.start();
            Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .target("1").load().migrate();
            JdbcTemplate sql = jdbc(postgres);
            seedLegacy(sql);
            // Simulate the old Hibernate-created database, which has no Flyway history.
            sql.execute("DROP TABLE flyway_schema_history");
            var flyway = flyway(postgres);
            assertThatThrownBy(() -> LegacySchemaMigration.migrate(flyway, false))
                    .isInstanceOf(org.flywaydb.core.api.FlywayException.class);
            LegacySchemaMigration.migrate(flyway, true);
            flyway.validate();
            assertThat(count(sql, "select count(*) from accounts")).isEqualTo(7);
            assertThat(value(sql, "select password_hash from accounts where id=1")).isEqualTo("synthetic-hash");
            assertThat(value(sql, "select access_role from accounts where id=1")).isEqualTo("PLATFORM_ADMIN");
            assertThat(value(sql, "select access_role from accounts where id=2")).isEqualTo("PLATFORM_ADMIN");
            assertThat(value(sql, "select access_role from accounts where id=3")).isEqualTo("HOSPITAL_ADMIN");
            assertThat(count(sql, "select count(*) from migration_review where reason='UNASSIGNED_ADMIN'")).isEqualTo(1);
            assertThat(count(sql, "select count(*) from migration_review where reason='UNASSIGNED_DOCTOR'")).isEqualTo(1);
            assertThat(value(sql, "select status from doctor_hospital_memberships where doctor_id=1")).isEqualTo("APPROVED");
            assertThat(value(sql, "select status from doctor_hospital_memberships where doctor_id=3")).isEqualTo("PENDING");
            assertThat(count(sql, "select count(*) from doctor_hospital_memberships where doctor_id=2")).isZero();
            assertThat(value(sql, "select hospital_id from appointments where id=1")).isEqualTo("legacy-hospital");
            assertThat(value(sql, "select workflow_status from appointments where id=2")).isEqualTo("REQUESTED");
            assertThat(value(sql, "select status from invoices")).isEqualTo("PAID");
            assertThat(value(sql, "select gateway from payments")).isEqualTo("simulated");
            assertThat(value(sql, "select medicine from prescription_items where legacy_position=1")).isEqualTo("Synthetic medicine");
            assertThat(count(sql, "select count(*) from invoice_lines")).isEqualTo(2);
            assertThat(count(sql, "select count(*) from documents where size_bytes=3")).isEqualTo(1);
            assertThat(count(sql, "select count(*) from outbox_events where attempts=2")).isEqualTo(1);
            assertThat(count(sql, "select count(*) from emergency_contacts")).isEqualTo(1);
            assertThat(count(sql, "select count(*) from consents")).isZero();
            assertThat(count(sql, "select count(*) from accounts where public_id is not null")).isEqualTo(7);
            assertThatThrownBy(() -> sql.execute("""
                INSERT INTO appointments(id,doctor_id,patient_id,slot_id,status)
                VALUES(99,1,1,2,'PENDING')
                """)).isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
            assertThatThrownBy(() -> sql.execute("""
                INSERT INTO accounts(id,email,password_hash,role,active,password_revision)
                VALUES(99,'OWNER@EXAMPLE.TEST','synthetic-hash','PATIENT',true,0)
                """)).isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
            sql.execute("CALL reconcile_legacy_domain()");
            assertThat(count(sql, "select count(*) from invoices")).isEqualTo(1);
            assertThat(count(sql, "select count(*) from prescription_items")).isEqualTo(1);
        }
    }

    @Test
    void refusesToAdoptAnUnrelatedSchema() {
        try (var postgres = new PostgreSQLContainer<>("postgres:16.11")) {
            postgres.start();
            jdbc(postgres).execute("CREATE TABLE unrelated(id bigint PRIMARY KEY)");
            assertThatThrownBy(() -> LegacySchemaMigration.migrate(flyway(postgres), true))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("does not match");
        }
    }

    private static Flyway flyway(PostgreSQLContainer<?> postgres) {
        return Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .javaMigrations(new com.learning.carelink.common.config.V14__Encrypt_sensitive_fields(
                    new com.learning.carelink.common.security.DataCipher(new byte[32])))
                .baselineOnMigrate(false).load();
    }

    private static JdbcTemplate jdbc(PostgreSQLContainer<?> postgres) {
        return new JdbcTemplate(new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
    }

    private static long count(JdbcTemplate sql, String query) {
        return sql.queryForObject(query, Long.class);
    }

    private static String value(JdbcTemplate sql, String query) {
        return sql.queryForObject(query, String.class);
    }

    private static void seedLegacy(JdbcTemplate sql) {
        sql.execute("INSERT INTO hospitals VALUES ('legacy-hospital','Synthetic Hospital','Test City','General')");
        sql.execute("""
            INSERT INTO accounts(id,email,password_hash,role,active,password_revision,is_verified,doctor_approved,master_admin,hospital_id)
            VALUES (1,'owner@example.test','synthetic-hash','CLINIC_ADMIN',true,0,true,true,true,null),
            (2,'unassigned@example.test','synthetic-hash','CLINIC_ADMIN',true,0,true,true,false,null),
            (3,'admin@example.test','synthetic-hash','CLINIC_ADMIN',true,0,true,true,false,'legacy-hospital'),
            (4,'doctor@example.test','synthetic-hash','DOCTOR',true,0,true,true,false,'legacy-hospital'),
            (5,'legacy-doctor@example.test','synthetic-hash','DOCTOR',true,0,true,true,false,null),
            (6,'patient@example.test','synthetic-hash','PATIENT',true,0,true,true,false,null),
            (7,'pending@example.test','synthetic-hash','DOCTOR',true,0,true,false,false,'legacy-hospital')
            """);
        sql.execute("""
            INSERT INTO doctor_profiles(id,account_id,specialization,consultation_fee)
            VALUES(1,4,'General',500),(2,5,'General',300),(3,7,'General',400)
            """);
        sql.execute("INSERT INTO patient_profiles(id,account_id,full_name,blood_group,emergency_contact) VALUES(1,6,'Synthetic Patient','O+','0000000000')");
        sql.execute("""
            INSERT INTO availability_slots(id,doctor_id,start_time,end_time,booked)
            VALUES(1,1,'2026-01-01 10:00','2026-01-01 10:30',true),
            (2,1,'2026-01-01 11:00','2026-01-01 11:30',true)
            """);
        sql.execute("""
            INSERT INTO appointments(id,doctor_id,patient_id,slot_id,status,diagnosis,medications)
            VALUES(1,1,1,1,'COMPLETED','Synthetic diagnosis','Synthetic medicine'),
            (2,1,1,2,'PENDING',null,null)
            """);
        sql.execute("""
            INSERT INTO care_invoices(id,appointment_id,doctor_fee,medicine_total,total,items_json,status,in_person_required,outcome,issued_at,paid_at)
            VALUES(1,1,500,20,520,'[{"name":"Synthetic medicine","quantity":2,"unitPrice":10,"morningDose":"1","instructions":"Synthetic instructions"}]',
            'DEMO_PAID',false,'RECOVERED','2026-01-01 10:30','2026-01-01 11:00')
            """);
        sql.execute("INSERT INTO doctor_certificates(account_id,media_type,content) VALUES(4,'application/pdf',decode('010203','hex'))");
        sql.execute("INSERT INTO pending_emails(recipient,event,send_after,attempts) VALUES('patient@example.test','APPOINTMENT_BOOKED',now(),2)");
    }
}
