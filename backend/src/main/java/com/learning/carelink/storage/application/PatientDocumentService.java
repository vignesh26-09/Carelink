package com.learning.carelink.storage.application;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.common.error.ResourceNotFoundException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PatientDocumentService {
    private final JdbcTemplate jdbc;
    private final CarelinkProperties properties;
    private final StorageService storage;
    public enum Kind { LAB_REPORT, ATTACHMENT }
    public record Document(UUID id,Kind kind,long size,String contentType,String checksum) {}
    public record Download(String contentType,long size,java.io.InputStream stream) {}

    public PageResponse<Document> list(long owner,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM documents d WHERE d.owner_id=? AND d.kind IN ('LAB_REPORT','ATTACHMENT')",Long.class,owner);
        var items=jdbc.query("""
            SELECT d.public_id,d.kind,d.size_bytes,d.content_type,d.checksum FROM documents d
            WHERE d.owner_id=? AND d.kind IN ('LAB_REPORT','ATTACHMENT') ORDER BY d.id DESC LIMIT ? OFFSET ?
            """,this::document,owner,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional
    public Document upload(long owner,Kind kind,byte[] bytes) {
        if(bytes.length==0||bytes.length>properties.storage().maxSize().toBytes())
            throw new IllegalArgumentException("File exceeds the allowed size.");
        String type=detectType(bytes);
        if(!properties.storage().allowedTypes().contains(type)) throw new IllegalArgumentException("Unsupported file type.");
        String hash;
        try { hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch(java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("Checksum unavailable."); }
        UUID id=UUID.randomUUID();
        byte[] thumbnail=type.startsWith("image/")?ImageThumbnails.create(bytes):null;
        String key=storage.put(bytes,type);
        String thumbnailKey=thumbnail==null?null:storage.put(thumbnail,"image/jpeg");
        jdbc.update("""
            INSERT INTO documents(public_id,owner_id,kind,storage_key,size_bytes,content_type,checksum,thumbnail_key,thumbnail_size)
            VALUES(?,?,?,?,?,?,?,?,?)
            """,id,owner,kind.name(),key,bytes.length,type,hash,thumbnailKey,thumbnail==null?null:thumbnail.length);
        return new Document(id,kind,bytes.length,type,hash);
    }

    @Transactional
    public void attach(long owner,long appointmentId,java.util.List<UUID> ids) {
        for(UUID id:new java.util.LinkedHashSet<>(ids)) {
            int changed=jdbc.update("""
                INSERT INTO appointment_documents(appointment_id,document_id,hospital_id)
                SELECT a.id,d.id,a.hospital_id FROM appointments a JOIN patient_profiles p ON p.id=a.patient_id
                JOIN documents d ON d.owner_id=p.account_id WHERE a.id=? AND p.account_id=? AND d.public_id=?
                AND d.kind IN ('LAB_REPORT','ATTACHMENT') ON CONFLICT DO NOTHING
                """,appointmentId,owner,id);
            if(changed!=1) throw new ResourceNotFoundException("Attachment not found.");
        }
    }
    @Transactional
    public void copyAttachments(long oldAppointment,long newAppointment) {
        jdbc.update("""
            INSERT INTO appointment_documents(appointment_id,document_id,hospital_id)
            SELECT a.id,d.document_id,a.hospital_id FROM appointment_documents d JOIN appointments a ON a.id=?
            WHERE d.appointment_id=? ON CONFLICT DO NOTHING
            """,newAppointment,oldAppointment);
    }
    public java.util.List<Document> appointmentDocuments(long appointmentId) {
        return jdbc.query("""
            SELECT d.public_id,d.kind,d.size_bytes,d.content_type,d.checksum FROM documents d
            JOIN appointment_documents ad ON ad.document_id=d.id WHERE ad.appointment_id=? ORDER BY d.id LIMIT 5
            """,this::document,appointmentId);
    }
    public Download appointmentDownload(long appointmentId,UUID documentId) {
        return jdbc.query("""
            SELECT d.content_type,d.size_bytes,d.storage_key,c.content FROM documents d
            JOIN appointment_documents ad ON ad.document_id=d.id LEFT JOIN patient_document_content c ON c.document_id=d.id
            WHERE ad.appointment_id=? AND d.public_id=?
            """,(rs,i)->new Download(rs.getString(1),rs.getLong(2),rs.getString(3).startsWith("database/")
                ?new java.io.ByteArrayInputStream(rs.getBytes(4)):storage.open(rs.getString(3))),appointmentId,documentId)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Attachment not found."));
    }

    public Download download(long owner,UUID id) {
        return jdbc.query("""
            SELECT d.content_type,d.size_bytes,d.storage_key,c.content FROM documents d LEFT JOIN patient_document_content c ON c.document_id=d.id
            WHERE d.owner_id=? AND d.public_id=? AND d.kind IN ('LAB_REPORT','ATTACHMENT')
            """,(rs,i)->new Download(rs.getString(1),rs.getLong(2),rs.getString(3).startsWith("database/")
                ?new java.io.ByteArrayInputStream(rs.getBytes(4)):storage.open(rs.getString(3))),owner,id).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("Document not found."));
    }

    public Download thumbnail(long owner,UUID id) {
        return jdbc.query("SELECT thumbnail_key,thumbnail_size FROM documents WHERE public_id=? AND owner_id=? AND kind IN ('LAB_REPORT','ATTACHMENT') AND thumbnail_key IS NOT NULL",
            (rs,n)->new Download("image/jpeg",rs.getLong(2),storage.open(rs.getString(1))),id,owner).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("Thumbnail not found."));
    }

    @Transactional
    public void delete(long owner,UUID id) {
        var keys=jdbc.query("DELETE FROM documents WHERE owner_id=? AND public_id=? AND kind IN ('LAB_REPORT','ATTACHMENT') RETURNING storage_key",(rs,n)->rs.getString(1),owner,id);
        if(keys.isEmpty()) throw new ResourceNotFoundException("Document not found.");
        // Object deletion is deferred to the orphan job so a rolled-back transaction cannot lose content.
    }

    private Document document(java.sql.ResultSet rs,int row) throws java.sql.SQLException {
        return new Document(rs.getObject(1,UUID.class),Kind.valueOf(rs.getString(2)),rs.getLong(3),rs.getString(4),rs.getString(5));
    }
    private static String detectType(byte[] data) {
        if(starts(data,0x25,0x50,0x44,0x46,0x2d)) return "application/pdf";
        if(starts(data,0xff,0xd8,0xff)) return "image/jpeg";
        if(starts(data,0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a)) return "image/png";
        throw new IllegalArgumentException("Unsupported file content.");
    }
    private static boolean starts(byte[] data,int... prefix) {
        if(data.length<prefix.length) return false;
        for(int i=0;i<prefix.length;i++) if(Byte.toUnsignedInt(data[i])!=prefix[i]) return false;
        return true;
    }
}
