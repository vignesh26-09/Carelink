package com.learning.carelink.storage.infra;

import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.storage.application.StorageService;
import io.minio.*;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix="carelink.storage",name="type",havingValue="s3")
public class S3Storage implements StorageService {
    private final MinioClient client;
    private final String bucket;
    public S3Storage(CarelinkProperties properties,org.springframework.core.env.Environment environment) {
        var config=properties.storage();
        if(config.endpoint().isBlank() || config.bucket().isBlank() || config.accessKey().isBlank() || config.secretKey().isBlank())
            throw new IllegalStateException("S3 storage configuration is incomplete.");
        if(environment.acceptsProfiles(org.springframework.core.env.Profiles.of("prod")) && !java.net.URI.create(config.endpoint()).getScheme().equalsIgnoreCase("https"))
            throw new IllegalStateException("Production S3 storage requires HTTPS.");
        bucket=config.bucket();
        client=MinioClient.builder().endpoint(config.endpoint()).credentials(config.accessKey(),config.secretKey()).build();
    }
    @Override public String put(byte[] content,String contentType) {
        String key="s3/"+UUID.randomUUID();
        try {client.putObject(PutObjectArgs.builder().bucket(bucket).object(object(key)).stream(new ByteArrayInputStream(content),content.length,-1).contentType(contentType).build());return key;}
        catch(Exception ex) {throw new IllegalStateException("Could not store document.");}
    }
    @Override public InputStream open(String key) {
        try {return client.getObject(GetObjectArgs.builder().bucket(bucket).object(object(key)).build());}
        catch(Exception ex) {throw new IllegalStateException("Stored document unavailable.");}
    }
    @Override public void delete(String key) {
        try {client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(object(key)).build());}
        catch(Exception ex) {throw new IllegalStateException("Could not remove stored object.");}
    }
    @Override public List<String> olderThan(Instant cutoff) {
        var keys=new ArrayList<String>();
        try {
            for(var result:client.listObjects(ListObjectsArgs.builder().bucket(bucket).prefix("carelink/").recursive(true).build())) {
                var object=result.get();String name=object.objectName();
                if(name.matches("carelink/[a-f0-9-]{36}") && object.lastModified().toInstant().isBefore(cutoff)) keys.add("s3/"+name.substring(9));
                if(keys.size()>=500) break;
            }
            return keys;
        } catch(Exception ex) {throw new IllegalStateException("Could not enumerate stored objects.");}
    }
    @Override public boolean healthy() {
        try{return client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());}
        catch(Exception ex){return false;}
    }
    private static String object(String key) {
        if(!key.matches("s3/[a-f0-9-]{36}")) throw new IllegalArgumentException("Invalid S3 storage key.");
        return "carelink/"+key.substring(3);
    }
}
