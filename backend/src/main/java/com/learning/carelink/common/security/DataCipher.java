package com.learning.carelink.common.security;

import com.learning.carelink.common.config.CarelinkProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class DataCipher {
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    @org.springframework.beans.factory.annotation.Autowired
    public DataCipher(CarelinkProperties properties) {
        this(CarelinkProperties.decodeKey(properties.security().dataKey()));
    }

    public DataCipher(byte[] keyBytes) {
        key = new SecretKeySpec(keyBytes, "AES");
    }

    public String encrypt(String value, String purpose) {
        if (value == null) return null;
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, nonce, value.getBytes(StandardCharsets.UTF_8), purpose);
        return "v1:" + Base64.getEncoder().encodeToString(nonce) + ":" + Base64.getEncoder().encodeToString(encrypted);
    }

    public String decrypt(String value, String purpose) {
        if (value == null) return null;
        String[] parts = value.split(":", -1);
        if (parts.length != 3 || !parts[0].equals("v1")) throw new IllegalStateException("Unknown encrypted data format");
        return new String(crypt(Cipher.DECRYPT_MODE, Base64.getDecoder().decode(parts[1]),
                Base64.getDecoder().decode(parts[2]), purpose), StandardCharsets.UTF_8);
    }

    private byte[] crypt(int mode, byte[] nonce, byte[] input, String purpose) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(purpose.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Protected data could not be processed");
        }
    }
}
