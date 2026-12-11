package com.triageiq.pii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PiiMaskingServiceTest {
    private final PiiDetector detector = new PiiDetector();
    private final AesGcmEncryptor encryptor = new AesGcmEncryptor(
            new PiiEncryptionProperties("0123456789abcdef0123456789abcdef"));
    private final PiiTokenVaultRepository repository = mock(PiiTokenVaultRepository.class);
    private final PiiMaskingService service =
            new PiiMaskingService(detector, encryptor, repository, 24);

    @Test
    void masksPiiAndSavesEncryptedVaultEntry() {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();

        PiiMaskingResult result =
                service.mask(tenantId, ticketId, "Call 9876543210 or email jane@example.com");

        assertThat(result.maskedText())
                .contains("<PHONE_1>")
                .contains("<EMAIL_1>")
                .doesNotContain("9876543210")
                .doesNotContain("jane@example.com");
        verify(repository, times(2)).save(any(PiiTokenVault.class));
    }

    @Test
    void repeatedPiiUsesTheSameToken() {
        PiiMaskingResult result = service.mask(
                UUID.randomUUID(), UUID.randomUUID(),
                "9876543210 then 9876543210");

        assertThat(result.maskedText()).isEqualTo("<PHONE_1> then <PHONE_1>");
    }

    @Test
    void unmaskUsesTenantScopedVaultEntry() {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        PiiTokenVault vault = new PiiTokenVault(
                tenantId, ticketId, "<PHONE_1>",
                encryptor.encrypt("9876543210"), PiiType.PHONE,
                Instant.now().plusSeconds(3600));
        when(repository.findByTenantIdAndTicketIdAndTokenAndExpiresAtAfter(
                any(), any(), any(), any())).thenReturn(Optional.of(vault));

        assertThat(service.unmask(tenantId, ticketId, "Call <PHONE_1>"))
                .isEqualTo("Call 9876543210");
    }

    @Test
    void expiredOrMissingTokenRemainsTokenized() {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        when(repository.findByTenantIdAndTicketIdAndTokenAndExpiresAtAfter(
                any(), any(), any(), any())).thenReturn(Optional.empty());

        assertThat(service.unmask(tenantId, ticketId, "Call <PHONE_1>"))
                .isEqualTo("Call <PHONE_1>");
    }
}
