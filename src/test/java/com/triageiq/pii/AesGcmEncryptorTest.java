package com.triageiq.pii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AesGcmEncryptorTest {
    private final AesGcmEncryptor encryptor = new AesGcmEncryptor(
            new PiiEncryptionProperties("0123456789abcdef0123456789abcdef"));

    @Test
    void encryptAndDecryptRoundTrip() {
        byte[] ciphertext = encryptor.encrypt("9876543210");
        assertThat(ciphertext).isNotEmpty();
        assertThat(ciphertext).isNotEqualTo("9876543210".getBytes(StandardCharsets.UTF_8));
        assertThat(encryptor.decrypt(ciphertext)).isEqualTo("9876543210");
    }

    @Test
    void nonceMakesCiphertextUnique() {
        byte[] first = encryptor.encrypt("4111111111111111");
        byte[] second = encryptor.encrypt("4111111111111111");
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void rejectsMissingKey() {
        assertThatThrownBy(() -> new AesGcmEncryptor(new PiiEncryptionProperties(" "))
                .encrypt("secret"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsTamperedPayload() {
        byte[] ciphertext = encryptor.encrypt("secret");
        ciphertext[ciphertext.length - 1] ^= 1;
        assertThatThrownBy(() -> encryptor.decrypt(ciphertext))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
