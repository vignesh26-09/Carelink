package com.learning.carelink.storage.application;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;

public interface StorageService {
    String put(byte[] content,String contentType);
    InputStream open(String key);
    void delete(String key);
    List<String> olderThan(Instant cutoff);
    boolean healthy();
}
