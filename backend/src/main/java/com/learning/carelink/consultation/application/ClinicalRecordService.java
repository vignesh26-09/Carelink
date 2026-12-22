package com.learning.carelink.consultation.application;

import com.learning.carelink.consultation.api.CarePlanDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClinicalRecordService {
    private final JdbcTemplate jdbc;
    private final com.learning.carelink.common.security.DataCipher cipher;
    private final ObjectMapper json;

    @Transactional
    public void started(Long appointmentId) {
        jdbc.update("""
            INSERT INTO consultations(appointment_id,hospital_id,started_at)
            SELECT id,hospital_id,now() FROM appointments WHERE id=?
            ON CONFLICT(appointment_id) DO UPDATE SET started_at=coalesce(consultations.started_at,excluded.started_at)
            """,appointmentId);
    }

    @Transactional
    public void completeLegacy(Long appointmentId,String diagnosis,List<String> medicines) {
        var items=medicines.stream().map(name->new Item(name,null,null,null)).toList();
        complete(appointmentId,diagnosis,items,medicines);
    }

    @Transactional
    public void completeCarePlan(Long appointmentId,CarePlanDto plan) {
        var items=plan.medicines().stream().map(m->new Item(m.name(),
                doses(m),m.mealTiming()==null?null:m.mealTiming().name(),m.instructions())).toList();
        complete(appointmentId,plan.diagnosis().strip(),items,plan.medicines());
        jdbc.update("UPDATE consultations SET notes=?,icd10_code=?,follow_up_date=? WHERE appointment_id=?",
            cipher.encrypt(plan.notes(),"consultation-notes"),plan.icd10Code(),plan.followUpDate(),appointmentId);
    }

    public record PrescriptionLine(String medicine,String dose,String frequency,Integer durationDays,String instructions) {}
    public record ConsultationView(java.util.UUID id,java.time.Instant startedAt,java.time.Instant endedAt,
        String diagnosis,String notes,java.time.LocalDate followUpDate,String icd10Code,List<PrescriptionLine> prescription) {}

    public ConsultationView detail(long appointmentId) {
        return jdbc.query("""
            SELECT public_id,started_at,ended_at,diagnosis,notes,follow_up_date,icd10_code FROM consultations WHERE appointment_id=?
            """,(rs,i)->new ConsultationView(rs.getObject(1,java.util.UUID.class),instant(rs,2),instant(rs,3),rs.getString(4),
                cipher.decrypt(rs.getString(5),"consultation-notes"),rs.getObject(6,java.time.LocalDate.class),rs.getString(7),jdbc.query("""
                    SELECT pi.medicine,pi.dose,pi.frequency,pi.duration_days,pi.instructions FROM prescription_items pi
                    JOIN prescriptions p ON p.id=pi.prescription_id WHERE p.appointment_id=? ORDER BY pi.id LIMIT 100
                    """,(line,j)->new PrescriptionLine(line.getString(1),line.getString(2),line.getString(3),line.getObject(4,Integer.class),line.getString(5)),appointmentId)),appointmentId)
            .stream().findFirst().orElseThrow(()->new com.learning.carelink.common.error.ResourceNotFoundException("Consultation not found."));
    }
    private static java.time.Instant instant(java.sql.ResultSet rs,int position) throws java.sql.SQLException {
        var value=rs.getObject(position,java.time.OffsetDateTime.class);
        return value==null?null:value.toInstant();
    }

    private record Item(String name,String dose,String frequency,String instructions) {}
    private static String doses(CarePlanDto.Medicine medicine) {
        return java.util.stream.Stream.of(medicine.morningDose(),medicine.afternoonDose(),medicine.nightDose())
                .map(dose->dose==null?"":dose).collect(java.util.stream.Collectors.joining(" / "));
    }

    private void complete(Long appointmentId,String diagnosis,List<Item> medicines,Object legacyJson) {
        Long consultationId=jdbc.queryForObject("""
            INSERT INTO consultations(appointment_id,hospital_id,ended_at,diagnosis)
            SELECT id,hospital_id,now(),? FROM appointments WHERE id=?
            ON CONFLICT(appointment_id) DO UPDATE SET ended_at=excluded.ended_at,diagnosis=excluded.diagnosis
            WHERE consultations.ended_at IS NULL RETURNING id
            """,Long.class,diagnosis,appointmentId);
        String medicationJson;
        try { medicationJson=json.writeValueAsString(legacyJson); }
        catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalStateException("Could not serialize prescription."); }
        Long prescriptionId=jdbc.queryForObject("""
            INSERT INTO prescriptions(appointment_id,diagnosis,medications_json,dispensed,consultation_id,hospital_id)
            SELECT id,?,?,false,?,hospital_id FROM appointments WHERE id=?
            RETURNING id
            """,Long.class,diagnosis,medicationJson,consultationId,appointmentId);
        for(int position=0;position<medicines.size();position++) {
            Item item=medicines.get(position);
            jdbc.update("""
                INSERT INTO prescription_items(prescription_id,hospital_id,medicine,dose,frequency,instructions,legacy_position)
                SELECT id,hospital_id,?,?,?,?,? FROM prescriptions WHERE id=?
                """,item.name(),item.dose(),item.frequency(),item.instructions(),position+1,prescriptionId);
        }
    }
}
