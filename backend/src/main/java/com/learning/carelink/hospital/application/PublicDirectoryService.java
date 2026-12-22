package com.learning.carelink.hospital.application;

import com.learning.carelink.hospital.domain.Hospital;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.doctor.api.PublicDoctorSummary;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import com.learning.carelink.common.error.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class PublicDirectoryService {
    private final NamedParameterJdbcTemplate jdbc;
    private final com.fasterxml.jackson.databind.ObjectMapper json;

    private static final String DOCTOR_FROM = """
        FROM doctor_profiles d JOIN accounts a ON a.id=d.account_id
        LEFT JOIN doctor_hospital_memberships m ON m.doctor_id=d.id AND m.status='APPROVED'
        LEFT JOIN hospitals h ON h.id=coalesce(m.hospital_id,a.hospital_id)
        LEFT JOIN LATERAL (SELECT min(s.start_time)::date next_date FROM availability_slots s
            WHERE s.doctor_id=d.id AND s.membership_id IS NOT DISTINCT FROM m.id AND NOT s.booked AND NOT s.withdrawn AND NOT EXISTS (SELECT 1 FROM checkout_holds ch WHERE ch.slot_id=s.id AND ch.expires_at>now()) AND s.start_time>now() AT TIME ZONE 'UTC') availability ON true
        WHERE a.role='DOCTOR' AND a.active AND a.is_verified AND a.doctor_approved
          AND (h.id IS NULL OR h.status='ACTIVE') AND (m.id IS NOT NULL OR a.hospital_id IS NULL)
        """;
    private static final String DOCTOR_FIELDS = """
        SELECT d.public_id,m.public_id membership_id,d.full_name,d.specialization,h.name hospital,d.languages,coalesce(m.fee,d.consultation_fee) consultation_fee,
            d.years_of_experience,d.photo,availability.next_date,coalesce(m.modes,ARRAY['IN_PERSON']) modes
        """;

    @org.springframework.cache.annotation.Cacheable(cacheNames="publicDoctors",condition="!T(org.springframework.transaction.support.TransactionSynchronizationManager).isActualTransactionActive()",sync=true)
    public PageResponse<PublicDoctorSummary> doctors(String specialty, String hospital, String language,
            BigDecimal minFee, BigDecimal maxFee, String mode, LocalDate availableBy, String sort, int page, int size) {
        var request = PageResponse.request(page,size,Sort.unsorted());
        if (minFee != null && minFee.signum()<0 || maxFee != null && maxFee.signum()<0
                || minFee != null && maxFee != null && minFee.compareTo(maxFee)>0)
            throw new IllegalArgumentException("Choose a valid fee range.");
        if (mode != null && !List.of("IN_PERSON","VIDEO").contains(mode))
            throw new IllegalArgumentException("Choose a valid appointment mode.");
        var params = new MapSqlParameterSource().addValue("specialty",specialty,java.sql.Types.VARCHAR)
                .addValue("hospital",hospital,java.sql.Types.VARCHAR).addValue("language",language,java.sql.Types.VARCHAR)
                .addValue("minFee",minFee,java.sql.Types.NUMERIC).addValue("maxFee",maxFee,java.sql.Types.NUMERIC)
                .addValue("mode",mode,java.sql.Types.VARCHAR).addValue("date",availableBy,java.sql.Types.DATE)
                .addValue("offset",request.getOffset()).addValue("size",size);
        String filters = """
            AND (:specialty IS NULL OR lower(d.specialization)=lower(:specialty))
            AND (:hospital IS NULL OR h.id=:hospital OR h.public_id::text=:hospital)
            AND (:language IS NULL OR :language=ANY(d.languages))
            AND (:minFee IS NULL OR coalesce(m.fee,d.consultation_fee)>=:minFee)
            AND (:maxFee IS NULL OR coalesce(m.fee,d.consultation_fee)<=:maxFee)
            AND (:mode IS NULL OR :mode=ANY(coalesce(m.modes,ARRAY['IN_PERSON'])))
            AND (:date IS NULL OR availability.next_date<=:date)
            """;
        String order = switch (sort) {
            case "name" -> "d.full_name ASC NULLS LAST,d.id,m.id";
            case "fee" -> "coalesce(m.fee,d.consultation_fee) ASC,d.id,m.id";
            case "experience" -> "d.years_of_experience DESC NULLS LAST,d.id,m.id";
            case "availability" -> "availability.next_date ASC NULLS LAST,d.id,m.id";
            default -> throw new IllegalArgumentException("Choose a supported sort.");
        };
        long total = jdbc.queryForObject("SELECT count(*) "+DOCTOR_FROM+filters,params,Long.class);
        var content = jdbc.query(DOCTOR_FIELDS+DOCTOR_FROM+filters+" ORDER BY "+order+" LIMIT :size OFFSET :offset",params,
                (rs,i)->doctor(rs));
        return new PageResponse<>(content,page,size,total,(int)Math.ceil((double)total/size));
    }

    @org.springframework.cache.annotation.Cacheable(cacheNames="publicDoctor",condition="!T(org.springframework.transaction.support.TransactionSynchronizationManager).isActualTransactionActive()",sync=true)
    public PublicDoctorSummary doctor(UUID id,UUID membershipId) {
        return jdbc.query(DOCTOR_FIELDS+DOCTOR_FROM+" AND d.public_id=:id AND (:membershipId::uuid IS NULL OR m.public_id=:membershipId) ORDER BY m.id NULLS LAST LIMIT 1",new MapSqlParameterSource("id",id).addValue("membershipId",membershipId),
                (rs,i)->doctor(rs)).stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Doctor not found."));
    }

    private static PublicDoctorSummary doctor(ResultSet rs) throws SQLException {
        var languages = rs.getArray("languages");
        List<String> spoken = languages == null ? List.of() : Arrays.asList((String[])languages.getArray());
        return new PublicDoctorSummary(rs.getObject("public_id",UUID.class),rs.getObject("membership_id",UUID.class),rs.getString("full_name"),
                rs.getString("specialization"),rs.getString("hospital"),spoken,
                rs.getBigDecimal("consultation_fee").toPlainString(),"INR",rs.getObject("years_of_experience",Integer.class),
                rs.getString("photo"),rs.getObject("next_date",LocalDate.class),Arrays.asList((String[])rs.getArray("modes").getArray()));
    }

    @io.swagger.v3.oas.annotations.media.Schema(name="PublicHospitalSummary")
    public record HospitalSummary(UUID id,String slug,String name,String address,String phone,String timezone,String focus,String imageUrl,java.util.Map<String,String> hours) {}
    public record DepartmentSummary(UUID id,String name,String description) {}
    public record HospitalDetail(HospitalSummary hospital,List<DepartmentSummary> departments) {}

    @org.springframework.cache.annotation.Cacheable(cacheNames="publicHospitals",condition="!T(org.springframework.transaction.support.TransactionSynchronizationManager).isActualTransactionActive()",sync=true)
    public PageResponse<HospitalSummary> hospitals(int page,int size) {
        var request = PageResponse.request(page,size,Sort.unsorted());
        var params=new MapSqlParameterSource().addValue("size",size).addValue("offset",request.getOffset());
        long total=jdbc.queryForObject("SELECT count(*) FROM hospitals WHERE status='ACTIVE'",params,Long.class);
        var content=jdbc.query("""
            SELECT public_id,slug,name,coalesce(address,place) address,phone,timezone,focus,images->>0 image_url,hours::text hours FROM hospitals
            WHERE status='ACTIVE' ORDER BY name,id LIMIT :size OFFSET :offset
            """,params,(rs,i)->hospital(rs));
        return new PageResponse<>(content,page,size,total,(int)Math.ceil((double)total/size));
    }

    @org.springframework.cache.annotation.Cacheable(cacheNames="publicHospital",condition="!T(org.springframework.transaction.support.TransactionSynchronizationManager).isActualTransactionActive()",sync=true)
    public HospitalDetail hospital(UUID id) {
        var params=new MapSqlParameterSource("id",id);
        var summary=jdbc.query("""
            SELECT public_id,slug,name,coalesce(address,place) address,phone,timezone,focus,images->>0 image_url,hours::text hours
            FROM hospitals WHERE public_id=:id AND status='ACTIVE'
            """,params,(rs,i)->hospital(rs)).stream().findFirst()
                .orElseThrow(()->new ResourceNotFoundException("Hospital not found."));
        var departments=jdbc.query("""
            SELECT d.public_id,d.name,d.description FROM departments d
            JOIN hospitals h ON h.id=d.hospital_id WHERE h.public_id=:id ORDER BY d.name LIMIT 100
            """,params,(rs,i)->new DepartmentSummary(rs.getObject("public_id",UUID.class),rs.getString("name"),rs.getString("description")));
        return new HospitalDetail(summary,departments);
    }

    private HospitalSummary hospital(ResultSet rs) throws SQLException {
        var hours=new java.util.LinkedHashMap<String,String>();
        try {
            var value=json.readTree(rs.getString("hours"));
            if(value.isObject()) value.fields().forEachRemaining(entry->hours.put(entry.getKey(),entry.getValue().asText(entry.getValue().toString())));
        } catch(com.fasterxml.jackson.core.JsonProcessingException ex) {throw new SQLException("Invalid hospital hours",ex);}
        return new HospitalSummary(rs.getObject("public_id",UUID.class),rs.getString("slug"),rs.getString("name"),
            rs.getString("address"),rs.getString("phone"),rs.getString("timezone"),rs.getString("focus"),rs.getString("image_url"),java.util.Map.copyOf(hours));
    }
}
