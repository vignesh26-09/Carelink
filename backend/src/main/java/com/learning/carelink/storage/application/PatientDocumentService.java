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
    public enum Kind { LAB_REPORT, ATTACHMENT }
    public record Document(UUID id,Kind kind,long size,String contentType,String checksum) {}
    public record Download(String contentType,byte[] bytes) {}

    public PageResponse<Document> list(long owner,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM documents d JOIN patient_document_content c ON c.document_id=d.id WHERE d.owner_id=?",Long.class,owner);
        var items=jdbc.query("""
            SELECT d.public_id,d.kind,d.size_bytes,d.content_type,d.checksum FROM documents d
            JOIN patient_document_content c ON c.document_id=d.id WHERE d.owner_id=? ORDER BY d.id DESC LIMIT ? OFFSET ?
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
        Long internal=jdbc.queryForObject("""
            INSERT INTO documents(public_id,owner_id,kind,storage_key,size_bytes,content_type,checksum)
            VALUES(?,?,?,?,?,?,?) RETURNING id
            """,Long.class,id,owner,kind.name(),"database/"+id,bytes.length,type,hash);
        jdbc.update("INSERT INTO patient_document_content(document_id,content) VALUES(?,?)",internal,bytes);
        return new Document(id,kind,bytes.length,type,hash);
    }

    public Download download(long owner,UUID id) {
        return jdbc.query("""
            SELECT d.content_type,c.content FROM documents d JOIN patient_document_content c ON c.document_id=d.id
            WHERE d.owner_id=? AND d.public_id=?
            """,(rs,i)->new Download(rs.getString(1),rs.getBytes(2)),owner,id).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("Document not found."));
    }

    @Transactional
    public void delete(long owner,UUID id) {
        if(jdbc.update("""
            DELETE FROM documents d WHERE d.owner_id=? AND d.public_id=?
            AND EXISTS (SELECT 1 FROM patient_document_content c WHERE c.document_id=d.id)
            """,owner,id)==0) throw new ResourceNotFoundException("Document not found.");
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
