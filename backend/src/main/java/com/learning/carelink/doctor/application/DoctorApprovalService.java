package com.learning.carelink.doctor.application;

import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.account.application.AccountAdministrationService;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.ClinicalScope;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.PendingEmail.Event;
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
    private final AccountAdministrationService administrators;
    private final CertificateService certificates;
    private final EmailNotifications notifications;
    private final jakarta.persistence.EntityManager entities;

    public record Application(UUID id,String fullName,String specialty,String status,boolean verified,boolean certificateUploaded) {}
    public record ApplicationState(String status,String reason) {}
    private record Review(long doctorId,long accountId,String status) {}

    public PageResponse<Application> applications(Account reviewer,int page,int size) {
        String hospital=assignedHospital(reviewer);
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM doctor_hospital_memberships WHERE hospital_id=? AND status='PENDING'",Long.class,hospital);
        var items=jdbc.query("""
            SELECT m.public_id,d.full_name,d.specialization,m.status,a.is_verified,(c.account_id IS NOT NULL)
            FROM doctor_hospital_memberships m JOIN doctor_profiles d ON d.id=m.doctor_id
            JOIN accounts a ON a.id=d.account_id LEFT JOIN doctor_certificates c ON c.account_id=a.id
            WHERE m.hospital_id=? AND m.status='PENDING' ORDER BY d.full_name,m.id LIMIT ? OFFSET ?
            """,(rs,i)->new Application(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getBoolean(5),rs.getBoolean(6)),
            hospital,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    public ApplicationState state(Account doctor) {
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
        administrators.approveDoctor(reviewer,review.doctorId());
    }

    @Transactional
    public void reject(Account reviewer,UUID id,String reason) {
        Review review=lockReview(reviewer,id);
        if (!"PENDING".equals(review.status())) throw new IllegalArgumentException("Only pending applications can be rejected.");
        Account doctor=accounts.findByIdForUpdate(review.accountId()).orElseThrow();
        doctor.suspendDoctor();
        entities.flush();
        jdbc.update("UPDATE doctor_hospital_memberships SET status='REJECTED',rejection_reason=? WHERE public_id=?",
                reason.strip(),id);
        notifications.enqueue(doctor,Event.DOCTOR_REJECTED);
    }

    @Transactional
    public void suspend(Account reviewer,UUID id,String reason) {
        Review review=lockReview(reviewer,id);
        if (!"APPROVED".equals(review.status())) throw new IllegalArgumentException("Only approved memberships can be suspended.");
        Account doctor=accounts.findByIdForUpdate(review.accountId()).orElseThrow();
        doctor.suspendDoctor();
        entities.flush();
        jdbc.update("UPDATE doctor_hospital_memberships SET status='SUSPENDED',rejection_reason=? WHERE public_id=?",reason.strip(),id);
        notifications.enqueue(doctor,Event.DOCTOR_SUSPENDED);
    }

    @Transactional
    public void reinstate(Account reviewer,UUID id) {
        Review review=lockReview(reviewer,id);
        if (!"SUSPENDED".equals(review.status())) throw new IllegalArgumentException("Only suspended memberships can be reinstated.");
        Account doctor=accounts.findByIdForUpdate(review.accountId()).orElseThrow();
        doctor.approveDoctor();
        entities.flush();
        jdbc.update("UPDATE doctor_hospital_memberships SET status='APPROVED',rejection_reason=NULL WHERE public_id=?",id);
        notifications.enqueue(doctor,Event.DOCTOR_APPROVED);
    }

    public org.springframework.http.ResponseEntity<byte[]> certificate(AccountUserDetails reviewer,UUID id) {
        return administrators.applicationCertificate(reviewer,review(reviewer.getAccount(),id).doctorId());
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
