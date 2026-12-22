package com.learning.carelink.doctor.application;

import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.account.application.AccountAdministrationService;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.ClinicalScope;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.NotificationTemplate;
import com.learning.carelink.storage.application.CertificateService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DoctorApprovalService {
    private final JdbcTemplate jdbc;
    private final AccountAccessService accounts;
    private final CertificateService certificates;
    private final EmailNotifications notifications;
    private final jakarta.persistence.EntityManager entities;

    @io.swagger.v3.oas.annotations.media.Schema(name="DoctorMembershipApplication")
    public record Application(UUID id,String fullName,String specialty,String status,boolean verified,boolean certificateUploaded) {}
    public record ApplicationState(String status,String reason) {}
    private record Review(long doctorId,long accountId,String status) {}

    @Transactional
    public UUID apply(long accountId,UUID hospitalId,UUID departmentId,java.math.BigDecimal fee,java.util.List<String> modes) {
        Account doctor=accounts.findByIdForUpdate(accountId).orElseThrow();
        if(doctor.getRole()!=com.learning.carelink.account.domain.Role.DOCTOR||!doctor.isVerified()||!doctor.isActive())
            throw new IllegalArgumentException("Verify your doctor account first.");
        if(modes.isEmpty()||modes.stream().anyMatch(mode->!java.util.Set.of("IN_PERSON","VIDEO").contains(mode)))
            throw new IllegalArgumentException("Choose valid consultation modes.");
        String hospital=jdbc.query("SELECT id FROM hospitals WHERE public_id=? AND status='ACTIVE'",
            (rs,i)->rs.getString(1),hospitalId).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("Hospital not found."));
        Long department=departmentId==null?null:jdbc.query("SELECT id FROM departments WHERE public_id=? AND hospital_id=?",
            (rs,i)->rs.getLong(1),departmentId,hospital).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("Department not found."));
        long profile=jdbc.query("SELECT id FROM doctor_profiles WHERE account_id=?",(rs,i)->rs.getLong(1),accountId)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Doctor profile not found."));
        var members=jdbc.query("""
            INSERT INTO doctor_hospital_memberships(doctor_id,hospital_id,department_id,status,fee,modes)
            VALUES(?,?,?,'PENDING',?,string_to_array(?,',')) ON CONFLICT(doctor_id,hospital_id) DO NOTHING RETURNING public_id
            """,(rs,i)->rs.getObject(1,UUID.class),profile,hospital,department,fee,String.join(",",new java.util.LinkedHashSet<>(modes)));
        if(members.isEmpty()) throw new IllegalArgumentException("A membership already exists for this hospital.");
        accounts.findByRoleAndActiveTrue(com.learning.carelink.account.domain.Role.CLINIC_ADMIN).stream()
            .filter(a->a.isVerified()&&!a.isMasterAdmin()&&hospital.equals(a.getHospitalId()))
            .forEach(a->notifications.enqueue(a,NotificationTemplate.DOCTOR_APPLIED));
        return members.getFirst();
    }

    public PageResponse<Application> applications(Account reviewer,int page,int size) {
        return memberships(reviewer,page,size,true);
    }

    public PageResponse<Application> memberships(Account reviewer,int page,int size,boolean pending) {
        String hospital=assignedHospital(reviewer);
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM doctor_hospital_memberships WHERE hospital_id=? AND (status='PENDING')=?",Long.class,hospital,pending);
        var items=jdbc.query("""
            SELECT m.public_id,d.full_name,d.specialization,m.status,a.is_verified,(c.account_id IS NOT NULL)
            FROM doctor_hospital_memberships m JOIN doctor_profiles d ON d.id=m.doctor_id
            JOIN accounts a ON a.id=d.account_id LEFT JOIN doctor_certificates c ON c.account_id=a.id
            WHERE m.hospital_id=? AND (m.status='PENDING')=? ORDER BY d.full_name,m.id LIMIT ? OFFSET ?
            """,(rs,i)->new Application(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getBoolean(5),rs.getBoolean(6)),
            hospital,pending,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    public ApplicationState state(Account doctor) {
        if(doctor.isDoctorApproved()) return new ApplicationState("APPROVED",null);
        return jdbc.query("""
            SELECT m.status,m.rejection_reason FROM doctor_hospital_memberships m
            JOIN doctor_profiles d ON d.id=m.doctor_id JOIN accounts a ON a.id=d.account_id
            WHERE a.id=? AND m.hospital_id=a.hospital_id
            """,(rs,i)->new ApplicationState(rs.getString(1),rs.getString(2)),doctor.getId())
            .stream().findFirst().orElse(new ApplicationState(doctor.isDoctorApproved()?"APPROVED":"PENDING",null));
    }

    @Transactional
    public void approve(AccountUserDetails reviewer,UUID id) {
        Review review=lockReview(reviewer.getAccount(),id);
        if (!"PENDING".equals(review.status())) throw new IllegalArgumentException("Only pending applications can be approved.");
        if (!certificates.existsById(review.accountId())) throw new IllegalArgumentException("Review the uploaded certificate before approving.");
        Account doctor=accounts.findByIdForUpdate(review.accountId()).orElseThrow();
        if(!doctor.isVerified()||!doctor.isActive()) throw new IllegalArgumentException("Doctor must be active and email verified.");
        jdbc.update("UPDATE doctor_hospital_memberships SET status='APPROVED',approved_by=?,approved_at=now(),rejection_reason=NULL WHERE public_id=?",
            reviewer.getAccount().getId(),id);
        refreshGate(doctor,review.doctorId());
        notifications.enqueue(doctor,NotificationTemplate.DOCTOR_APPROVED);
    }

    @Transactional
    public void reject(Account reviewer,UUID id,String reason) {
        Review review=lockReview(reviewer,id);
        if (!"PENDING".equals(review.status())) throw new IllegalArgumentException("Only pending applications can be rejected.");
        Account doctor=accounts.findByIdForUpdate(review.accountId()).orElseThrow();
        jdbc.update("UPDATE doctor_hospital_memberships SET status='REJECTED',rejection_reason=? WHERE public_id=?",
                reason.strip(),id);
        refreshGate(doctor,review.doctorId());
        notifications.enqueue(doctor,NotificationTemplate.DOCTOR_REJECTED);
    }

    @Transactional
    public void suspend(Account reviewer,UUID id,String reason) {
        Review review=lockReview(reviewer,id);
        if (!"APPROVED".equals(review.status())) throw new IllegalArgumentException("Only approved memberships can be suspended.");
        Account doctor=accounts.findByIdForUpdate(review.accountId()).orElseThrow();
        jdbc.update("UPDATE doctor_hospital_memberships SET status='SUSPENDED',rejection_reason=? WHERE public_id=?",reason.strip(),id);
        refreshGate(doctor,review.doctorId());
        notifications.enqueue(doctor,NotificationTemplate.DOCTOR_SUSPENDED);
    }

    @Transactional
    public void reinstate(Account reviewer,UUID id) {
        Review review=lockReview(reviewer,id);
        if (!"SUSPENDED".equals(review.status())) throw new IllegalArgumentException("Only suspended memberships can be reinstated.");
        Account doctor=accounts.findByIdForUpdate(review.accountId()).orElseThrow();
        jdbc.update("UPDATE doctor_hospital_memberships SET status='APPROVED',rejection_reason=NULL WHERE public_id=?",id);
        refreshGate(doctor,review.doctorId());
        notifications.enqueue(doctor,NotificationTemplate.DOCTOR_APPROVED);
    }

    public org.springframework.http.ResponseEntity<byte[]> certificate(AccountUserDetails reviewer,UUID id) {
        Review review=review(reviewer.getAccount(),id);
        if(!review.status().equals("PENDING")) throw new ResourceNotFoundException("Doctor application not found.");
        Account doctor=accounts.findById(review.accountId()).orElseThrow();
        if(!doctor.isVerified()||!doctor.isActive()) throw new ResourceNotFoundException("Doctor application not found.");
        return com.learning.carelink.account.application.ProfileManagementService.download(certificates,review.accountId());
    }

    private void refreshGate(Account doctor,long profileId) {
        boolean approved=Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM doctor_hospital_memberships WHERE doctor_id=? AND status='APPROVED')",Boolean.class,profileId));
        if(approved) doctor.approveDoctor();
        else doctor.suspendDoctor();
        entities.flush();
    }

    private Review lockReview(Account reviewer,UUID id) {
        Review initial=review(reviewer,id);
        accounts.findByIdForUpdate(initial.accountId()).orElseThrow();
        Account freshReviewer=accounts.findByIdForUpdate(reviewer.getId()).orElseThrow();
        return review(freshReviewer,id);
    }

    private Review review(Account reviewer,UUID id) {
        return jdbc.query("""
            SELECT d.id,d.account_id,m.status FROM doctor_hospital_memberships m JOIN doctor_profiles d ON d.id=m.doctor_id
            WHERE m.public_id=? AND m.hospital_id=?
            """,(rs,i)->new Review(rs.getLong(1),rs.getLong(2),rs.getString(3)),id,assignedHospital(reviewer))
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Doctor membership not found."));
    }

    private static String assignedHospital(Account reviewer) {
        String hospital=ClinicalScope.hospital(reviewer);
        if(hospital==null) throw new org.springframework.security.access.AccessDeniedException("Assign a hospital before reviewing memberships.");
        return hospital;
    }
}
