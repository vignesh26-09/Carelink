package com.learning.carelink.storage.infra;

import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.storage.application.StorageService;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix="carelink.storage",name="type",havingValue="local",matchIfMissing=true)
public class LocalStorage implements StorageService {
    private final Path root;
    public LocalStorage(CarelinkProperties properties) {
        try {root=Files.createDirectories(Path.of(properties.storage().path()).toAbsolutePath().normalize()).toRealPath();}
        catch(IOException ex) {throw new IllegalStateException("Private storage directory unavailable.");}
    }
    @Override public String put(byte[] content,String type) {
        String key="local/"+UUID.randomUUID();Path target=resolve(key);
        try {Files.write(target,content,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);return key;}
        catch(IOException ex) {throw new IllegalStateException("Could not store document.");}
    }
    @Override public InputStream open(String key) {
        try {return Files.newInputStream(resolve(key),LinkOption.NOFOLLOW_LINKS);}
        catch(IOException ex) {throw new IllegalStateException("Stored document unavailable.");}
    }
    @Override public void delete(String key) {
        try {Files.deleteIfExists(resolve(key));}catch(IOException ex) {throw new IllegalStateException("Could not remove stored object.");}
    }
    @Override public List<String> olderThan(Instant cutoff) {
        try(var paths=Files.list(root)) {
            return paths.filter(path->path.getFileName().toString().matches("[a-f0-9-]{36}") && Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))
                    .filter(path->older(path,cutoff)).limit(500).map(path->"local/"+path.getFileName()).toList();
        } catch(IOException ex) {throw new IllegalStateException("Could not enumerate stored objects.");}
    }
    private static boolean older(Path path,Instant cutoff) {
        try{return Files.getLastModifiedTime(path,LinkOption.NOFOLLOW_LINKS).toInstant().isBefore(cutoff);}
        catch(IOException ex){return false;}
    }
    @Override public boolean healthy() {
        Path probe=null;
        try {probe=Files.createTempFile(root,".health-",".tmp");Files.writeString(probe,"ok");return Files.readString(probe).equals("ok");}
        catch(IOException ex){return false;}
        finally {if(probe!=null) try{Files.deleteIfExists(probe);}catch(IOException ignored){}}
    }
    private Path resolve(String key) {
        if(!key.matches("local/[a-f0-9-]{36}")) throw new IllegalArgumentException("Invalid local storage key.");
        return root.resolve(key.substring(6));
    }
}
