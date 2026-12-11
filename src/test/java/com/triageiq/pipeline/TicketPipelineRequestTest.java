package com.triageiq.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketPipelineRequestTest {
    @Test
    void retriesFailuresWithBackoffAndStopsAfterMaximumAttempts() {
        TicketPipelineRequest request =
                new TicketPipelineRequest(UUID.randomUUID(), UUID.randomUUID());

        for (int attempt = 1; attempt < 5; attempt++) {
            request.markProcessing();
            assertThat(request.markFailure("ModelUnavailable")).isFalse();
        }

        request.markProcessing();
        assertThat(request.markFailure("ModelUnavailable")).isTrue();
    }

    @Test
    void marksSuccessfulRequestCompleted() {
        TicketPipelineRequest request =
                new TicketPipelineRequest(UUID.randomUUID(), UUID.randomUUID());
        request.markProcessing();
        request.markCompleted();

        assertThat(request.attempts()).isEqualTo(1);
        assertThat(request.status()).isEqualTo("COMPLETED");
    }
}
