package com.empuci.school_mgt_system.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class SecretCipher {

    private static final int IV_LEN = 12;      // GCM recommended
    private static final int TAG_LEN_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public SecretCipher(@Value("${app.encryption-key}") String base64Key) {
        this.key = new SecretKeySpec(Base64.getDecoder().decode(base64Key), "AES");
    }

    public String encrypt(String plaintext) {
        try {
            byte[] iv = new byte[IV_LEN];
            random.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LEN_BITS, iv));
            byte[] ct = c.doFinal(plaintext.getBytes("UTF-8"));

            // prefix with a scheme tag so you can rotate ciphers later
            ByteBuffer buf = ByteBuffer.allocate(1 + IV_LEN + ct.length);
            buf.put((byte) 0x01);         // scheme v1
            buf.put(iv);
            buf.put(ct);
            return "enc:v1:" + Base64.getEncoder().encodeToString(buf.array());
        } catch (Exception e) {
            throw new IllegalStateException("encrypt failed", e);
        }
    }

    public String decrypt(String stored) {
        if (stored == null || !stored.startsWith("enc:v1:")) return stored;
        try {
            byte[] all = Base64.getDecoder().decode(stored.substring("enc:v1:".length()));
            ByteBuffer buf = ByteBuffer.wrap(all);
            buf.get();                            // scheme byte
            byte[] iv = new byte[IV_LEN]; buf.get(iv);
            byte[] ct = new byte[buf.remaining()]; buf.get(ct);

            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LEN_BITS, iv));
            return new String(c.doFinal(ct), "UTF-8");
        } catch (Exception e) {
            throw new IllegalStateException("decrypt failed", e);
        }
    }
}