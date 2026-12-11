package com.triageiq.pii;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PiiOutputScannerTest {
    private final PiiOutputScanner scanner = new PiiOutputScanner(new PiiDetector());

    @Test
    void redactsPiiFromAssistantOutput() {
        String output = "Your refund is on 9876543210. Contact jane@example.com.";

        assertThat(scanner.containsPii(output)).isTrue();
        assertThat(scanner.scanAndRedact(output))
                .doesNotContain("9876543210")
                .doesNotContain("jane@example.com")
                .contains("<PHONE_REDACTED>")
                .contains("<EMAIL_REDACTED>");
    }

    @Test
    void leavesCleanOutputUnchanged() {
        assertThat(scanner.scanAndRedact("Refunds take 5 to 7 days"))
                .isEqualTo("Refunds take 5 to 7 days");
    }
}
