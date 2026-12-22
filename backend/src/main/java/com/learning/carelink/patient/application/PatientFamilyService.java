package com.learning.carelink.patient.application;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PatientFamilyService {
    private final JdbcTemplate jdbc;
    private final com.learning.carelink.common.security.DataCipher cipher;
    public record Dependent(UUID id,String fullName,String relation,LocalDate dateOfBirth,String gender) {}
    public record EmergencyContact(UUID id,String fullName,String relation,String phone) {}

    public record Consent(String type,String version,java.time.Instant acceptedAt) {}
    public record WalkInPatient(UUID id,String fullName) {}

    public PageResponse<Consent> consents(long accountId,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM consents WHERE account_id=?",Long.class,accountId);
        var items=jdbc.query("SELECT type,version,accepted_at FROM consents WHERE account_id=? ORDER BY accepted_at DESC,id DESC LIMIT ? OFFSET ?",
            (rs,i)->new Consent(rs.getString(1),rs.getString(2),rs.getObject(3,java.time.OffsetDateTime.class).toInstant()),accountId,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    public WalkInPatient verifiedPatient(String email) {
        return jdbc.query("""
            SELECT p.public_id,p.full_name FROM patient_profiles p JOIN accounts a ON a.id=p.account_id
            WHERE a.email=? AND a.role='PATIENT' AND a.active AND a.is_verified
            """,(rs,i)->new WalkInPatient(rs.getObject(1,UUID.class),rs.getString(2)),email.strip().toLowerCase(java.util.Locale.ROOT))
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Verified patient account not found."));
    }

    private long profileId(long accountId) {
        return jdbc.query("SELECT id FROM patient_profiles WHERE account_id=?",(rs,i)->rs.getLong(1),accountId)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Patient profile not found."));
    }

    public long patientAccountId(UUID patientId) {
        return jdbc.query("SELECT account_id FROM patient_profiles WHERE public_id=?",(rs,i)->rs.getLong(1),patientId)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Patient profile not found."));
    }

    public PageResponse<Dependent> dependents(long accountId,int page,int size) {
        long patient=profileId(accountId);
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM dependents WHERE patient_id=?",Long.class,patient);
        var items=jdbc.query("""
            SELECT public_id,full_name,relation,date_of_birth,gender FROM dependents
            WHERE patient_id=? ORDER BY id LIMIT ? OFFSET ?
            """,(rs,i)->dependent(rs),patient,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional
    public Dependent addDependent(long accountId,String name,String relation,LocalDate dob,String gender) {
        return jdbc.queryForObject("""
            INSERT INTO dependents(patient_id,full_name,relation,date_of_birth,gender)
            VALUES(?,?,?,?,?) RETURNING public_id,full_name,relation,date_of_birth,gender
            """,(rs,i)->dependent(rs),profileId(accountId),name.strip(),relation.strip(),dob,gender);
    }

    @Transactional
    public Dependent updateDependent(long accountId,UUID id,String name,String relation,LocalDate dob,String gender) {
        return jdbc.query("""
            UPDATE dependents SET full_name=?,relation=?,date_of_birth=?,gender=? WHERE patient_id=? AND public_id=?
            RETURNING public_id,full_name,relation,date_of_birth,gender
            """,(rs,i)->dependent(rs),name.strip(),relation.strip(),dob,gender,profileId(accountId),id)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Family member not found."));
    }

    @Transactional
    public void removeDependent(long accountId,UUID id) {
        if(jdbc.update("DELETE FROM dependents WHERE patient_id=? AND public_id=?",profileId(accountId),id)==0)
            throw new ResourceNotFoundException("Family member not found.");
    }

    public Long ownedDependentId(long accountId,UUID id) {
        if(id==null) return null;
        return jdbc.query("SELECT id FROM dependents WHERE patient_id=? AND public_id=?",(rs,i)->rs.getLong(1),profileId(accountId),id)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Family member not found."));
    }

    public Dependent dependentByInternalId(Long id) {
        if (id==null) return null;
        return jdbc.query("SELECT public_id,full_name,relation,date_of_birth,gender FROM dependents WHERE id=?",
                (rs,i)->dependent(rs),id).stream().findFirst().orElse(null);
    }

    public java.util.Map<Long,Dependent> dependentsByInternalIds(java.util.Collection<Long> ids) {
        if(ids.isEmpty()) return java.util.Map.of();
        var named=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc);
        return named.query("SELECT public_id,full_name,relation,date_of_birth,gender,id FROM dependents WHERE id IN (:ids)",java.util.Map.of("ids",ids),rs->{
            var result=new java.util.HashMap<Long,Dependent>();
            while(rs.next()) result.put(rs.getLong(6),dependent(rs));
            return result;
        });
    }

    private static Dependent dependent(ResultSet rs) throws SQLException {
        return new Dependent(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getObject(4,LocalDate.class),rs.getString(5));
    }

    public PageResponse<EmergencyContact> contacts(long accountId,int page,int size) {
        long patient=profileId(accountId);
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM emergency_contacts WHERE patient_id=?",Long.class,patient);
        var items=jdbc.query("SELECT public_id,full_name,relation,phone FROM emergency_contacts WHERE patient_id=? ORDER BY id LIMIT ? OFFSET ?",
            (rs,i)->contact(rs),patient,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional
    public EmergencyContact addContact(long accountId,String name,String relation,String phone) {
        return jdbc.queryForObject("""
            INSERT INTO emergency_contacts(patient_id,full_name,relation,phone) VALUES(?,?,?,?)
            RETURNING public_id,full_name,relation,phone
            """,(rs,i)->contact(rs),profileId(accountId),name.strip(),relation.strip(),phone.strip());
    }

    @Transactional
    public EmergencyContact updateContact(long accountId,UUID id,String name,String relation,String phone) {
        return jdbc.query("""
            UPDATE emergency_contacts SET full_name=?,relation=?,phone=? WHERE patient_id=? AND public_id=?
            RETURNING public_id,full_name,relation,phone
            """,(rs,i)->contact(rs),name.strip(),relation.strip(),phone.strip(),profileId(accountId),id)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Emergency contact not found."));
    }

    @Transactional
    public void removeContact(long accountId,UUID id) {
        if(jdbc.update("DELETE FROM emergency_contacts WHERE patient_id=? AND public_id=?",profileId(accountId),id)==0)
            throw new ResourceNotFoundException("Emergency contact not found.");
    }

    private static EmergencyContact contact(ResultSet rs) throws SQLException {
        return new EmergencyContact(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4));
    }

    public record Profile(UUID id,String fullName,LocalDate dateOfBirth,String gender,String bloodGroup,
                          String phone,String address,String allergies,String conditions) {}
    public Profile profile(long accountId) {
        return jdbc.query("""
            SELECT public_id,full_name,date_of_birth,gender,blood_group,phone,address,allergies,conditions
            FROM patient_profiles WHERE account_id=?
            """,(rs,i)->new Profile(rs.getObject(1,UUID.class),rs.getString(2),rs.getObject(3,LocalDate.class),
                rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),cipher.decrypt(rs.getString(8),"patient-allergies"),cipher.decrypt(rs.getString(9),"patient-conditions")),accountId)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Patient profile not found."));
    }
    @Transactional
    public Profile updateProfile(long accountId,String name,LocalDate dob,String gender,String bloodGroup,
                                 String phone,String address,String allergies,String conditions) {
        long patient=profileId(accountId);
        jdbc.update("""
            UPDATE patient_profiles SET full_name=?,date_of_birth=?,gender=?,blood_group=?,phone=?,address=?,allergies=?,conditions=?
            WHERE id=?
            """,name.strip(),dob,gender,bloodGroup,phone,address,cipher.encrypt(allergies,"patient-allergies"),cipher.encrypt(conditions,"patient-conditions"),patient);
        return profile(accountId);
    }

    @Transactional
    public void acceptConsent(long accountId,String type,String version) {
        if(!java.util.Set.of("TERMS","PRIVACY").contains(type)) throw new IllegalArgumentException("Unsupported consent.");
        jdbc.update("""
            INSERT INTO consents(account_id,type,version,accepted_at) VALUES(?,?,?,now()) ON CONFLICT DO NOTHING
            """,accountId,type,version);
    }
}
