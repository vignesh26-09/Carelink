package com.learning.carelink.storage.infra;

import com.learning.carelink.storage.application.StorageService;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component @RequiredArgsConstructor
@ConditionalOnProperty(prefix="carelink.storage",name="type",havingValue="database")
public class DatabaseStorage implements StorageService {
    private final JdbcTemplate jdbc;
    @Override public String put(byte[] content,String type) {
        String key="db-object/"+UUID.randomUUID();jdbc.update("INSERT INTO stored_objects(storage_key,content) VALUES (?,?)",key,content);return key;
    }
    @Override public InputStream open(String key) {
        return jdbc.query("SELECT content FROM stored_objects WHERE storage_key=?",(rs,n)->new ByteArrayInputStream(rs.getBytes(1)),key)
            .stream().findFirst().orElseThrow(()->new IllegalStateException("Stored document unavailable."));
    }
    @Override public void delete(String key) {jdbc.update("DELETE FROM stored_objects WHERE storage_key=?",key);}
    @Override public List<String> olderThan(Instant cutoff) {
        return jdbc.queryForList("SELECT storage_key FROM stored_objects WHERE created_at<? ORDER BY created_at",String.class,java.sql.Timestamp.from(cutoff));
    }
    @Override public boolean healthy() {jdbc.queryForList("SELECT storage_key FROM stored_objects LIMIT 1",String.class);return true;}
}
