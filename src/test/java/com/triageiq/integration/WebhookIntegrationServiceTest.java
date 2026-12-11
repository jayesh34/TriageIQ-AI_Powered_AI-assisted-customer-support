package com.triageiq.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.triageiq.common.TriageException;
import com.triageiq.pii.AesGcmEncryptor;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class WebhookIntegrationServiceTest {
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final AesGcmEncryptor encryptor = mock(AesGcmEncryptor.class);
    private final WebhookIntegrationService service =
            new WebhookIntegrationService(jdbcTemplate, encryptor);

    @Test
    void signsExactTimestampEventAndRawBodyWithHmacSha256() {
        String signature = WebhookIntegrationService.sign(
                "secret-key", "1700000000", "event-123",
                "{\"a\":1}".getBytes(StandardCharsets.UTF_8));

        assertThat(signature)
                .isEqualTo("5d145bee147f168f93af7323f1545758798f15f6f32aed82decd0de2d70bcc03");
    }

    @Test
    void rejectsExpiredWebhookBeforeLookingUpTenantCredentials() {
        assertThatThrownBy(() -> service.verify(
                        "acme", WebhookIntegrationService.Source.CRM,
                        "1", "event-123", "00".repeat(32), new byte[] {1}))
                .isInstanceOf(TriageException.class)
                .hasMessageContaining("Invalid webhook authentication");

        verifyNoInteractions(jdbcTemplate, encryptor);
    }
}
