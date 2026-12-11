package com.triageiq.pii;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class AesGcmEncryptor {
    private static final int GCM_TAG_BITS = 128;
    private static final int NONCE_SIZE = 12;
    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public AesGcmEncryptor(PiiEncryptionProperties properties) {
        String configured = properties.aesGcmKey();
        if (configured == null || configured.isBlank()) {
            throw new IllegalStateException(
                    "TRIAGEIQ_AES_GCM_KEY must be configured with a 32-byte key");
        }
        this.key = new SecretKeySpec(decodeKey(configured), "AES");
    }

    public byte[] encrypt(String plaintext) {
        try {
            byte[] nonce = new byte[NONCE_SIZE];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, nonce));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(nonce.length + ciphertext.length)
                    .put(nonce)
                    .put(ciphertext)
                    .array();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Failed to encrypt PII", exception);
        }
    }

    public String decrypt(byte[] encrypted) {
        if (encrypted == null || encrypted.length <= NONCE_SIZE) {
            throw new IllegalArgumentException("Invalid encrypted PII payload");
        }
        try {
            byte[] nonce = new byte[NONCE_SIZE];
            byte[] ciphertext = new byte[encrypted.length - NONCE_SIZE];
            System.arraycopy(encrypted, 0, nonce, 0, NONCE_SIZE);
            System.arraycopy(encrypted, NONCE_SIZE, ciphertext, 0, ciphertext.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, nonce));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException exception) {
            throw new IllegalArgumentException("Failed to decrypt PII", exception);
        }
    }

    private byte[] decodeKey(String configured) {
        if (configured.matches("(?i)[0-9a-f]{64}")) {
            return hexToBytes(configured);
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(configured);
            if (decoded.length == 32) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
        }
        byte[] utf8 = configured.getBytes(StandardCharsets.UTF_8);
        if (utf8.length == 32) {
            return utf8;
        }
        throw new IllegalStateException(
                "TRIAGEIQ_AES_GCM_KEY must be 32 bytes, 64 hexadecimal characters, or Base64");
    }

    private byte[] hexToBytes(String hex) {
        byte[] bytes = new byte[32];
        for (int i = 0; i < 32; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes;
    }
}
