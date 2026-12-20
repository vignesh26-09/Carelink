package com.learning.carelink.hospital.application;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.appointment.domain.AppointmentStatus;
import com.learning.carelink.appointment.application.AppointmentAccessService;
import com.learning.carelink.common.security.ClinicalScope;
import java.math.BigDecimal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final NamedParameterJdbcTemplate jdbc;
    private final AppointmentAccessService appointments;
    private final CarelinkProperties properties;
    private final jakarta.persistence.EntityManager entities;

    public record Dashboard(long completedVisits, long patientsConsulted, long inQueue, long pendingAppointments,
                            long inProgress, long patientsReportedRecovered, long inPersonReferrals,
                            BigDecimal demoDoctorEarnings, BigDecimal demoMedicineRevenue,
                            BigDecimal demoGrossRevenue, BigDecimal outstanding, boolean demoPaymentsEnabled) {}

    @org.springframework.transaction.annotation.Transactional(readOnly=true)
    public Dashboard dashboard(Account account) {
        // A caller may have joined a write transaction; JDBC does not auto-flush JPA changes.
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            entities.flush();
        }
        String scope = account.getRole().name();
        String hospital = null;
        if (scope.equals("CLINIC_ADMIN")) {
            if (account.isMasterAdmin()) scope = "PLATFORM";
            else hospital = ClinicalScope.hospital(account);
        }
        if(scope.equals("STAFF")) hospital=ClinicalScope.staffHospital(account);
        var parameters = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource()
                .addValue("scope", scope).addValue("id", account.getId())
                .addValue("hospital", hospital, java.sql.Types.VARCHAR);
        return jdbc.queryForObject("""
            SELECT count(*) FILTER (WHERE v.status='COMPLETED') completed,
                count(DISTINCT v.patient_id) FILTER (WHERE v.status='COMPLETED') patients,
                count(*) FILTER (WHERE v.status IN ('PENDING','CONFIRMED')) queue,
                count(*) FILTER (WHERE v.status='PENDING') pending,
                count(*) FILTER (WHERE v.status='IN_PROGRESS') progress,
                count(DISTINCT v.patient_id) FILTER (WHERE v.status='COMPLETED' AND i.outcome='RECOVERED') recovered,
                count(*) FILTER (WHERE i.in_person_required) referrals,
                coalesce(sum(i.doctor_fee) FILTER (WHERE i.status='DEMO_PAID'),0) doctor_earnings,
                coalesce(sum(i.medicine_total) FILTER (WHERE i.status='DEMO_PAID'),0) medicine_earnings,
                coalesce(sum(i.total) FILTER (WHERE i.status='DEMO_PAID'),0) gross,
                coalesce(sum(i.total) FILTER (WHERE i.status<>'DEMO_PAID'),0) outstanding
            FROM appointments v JOIN patient_profiles p ON p.id=v.patient_id
                JOIN doctor_profiles d ON d.id=v.doctor_id JOIN accounts da ON da.id=d.account_id
                LEFT JOIN care_invoices i ON i.appointment_id=v.id
            WHERE :scope='PLATFORM' OR (:scope='PATIENT' AND p.account_id=:id)
               OR (:scope='DOCTOR' AND d.account_id=:id)
               OR (:scope IN ('CLINIC_ADMIN','STAFF') AND v.hospital_id IS NOT DISTINCT FROM :hospital)
            """, parameters, (rs, row) -> new Dashboard(rs.getLong("completed"),rs.getLong("patients"),
                rs.getLong("queue"),rs.getLong("pending"),rs.getLong("progress"),rs.getLong("recovered"),rs.getLong("referrals"),
                rs.getBigDecimal("doctor_earnings"),rs.getBigDecimal("medicine_earnings"),rs.getBigDecimal("gross"),
                rs.getBigDecimal("outstanding"),properties.payments().demoEnabled()));
    }

    public Map<String,Long> publicImpact() {
        var impact = appointments.countImpactByStatus(AppointmentStatus.COMPLETED);
        return Map.of("patientsConsulted",impact.patientsConsulted(),"completedConsultations",impact.completedConsultations());
    }
}
