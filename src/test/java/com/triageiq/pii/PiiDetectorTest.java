package com.triageiq.pii;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PiiDetectorTest {
    private final PiiDetector detector = new PiiDetector();

    @Test
    void validatesVerhoeffAadhaar() {
        assertThat(detector.isValidAadhaar("123456789010")).isTrue();
        assertThat(detector.isValidAadhaar("123456789011")).isFalse();
        assertThat(detector.isValidAadhaar("123")).isFalse();
        assertThat(detector.isValidAadhaar("12a456789012")).isFalse();
    }

    @Test
    void validatesLuhnCardNumbers() {
        assertThat(detector.isValidLuhn("4111111111111111")).isTrue();
        assertThat(detector.isValidLuhn("4111111111111112")).isFalse();
        assertThat(detector.isValidLuhn("123")).isFalse();
        assertThat(detector.isValidLuhn("4111-a11111111111")).isFalse();
    }

    @Test
    void detectsSupportedPiiTypes() {
        String text = "Customer ABCDE1234F, email jane.doe@example.com, phone +91 9876543210,"
                + " Aadhaar 123456789010, card 4111111111111111";

        var matches = detector.detect(text);

        assertThat(matches).extracting(PiiMatch::type)
                .containsExactlyInAnyOrder(PiiType.PAN, PiiType.EMAIL, PiiType.PHONE,
                        PiiType.AADHAAR, PiiType.CARD);
    }

    @Test
    void ignoresInvalidAadhaarAndCard() {
        String text = "Aadhaar 123456789011 card 4111111111111112";
        assertThat(detector.detect(text)).isEmpty();
    }

    @Test
    void resolvesOverlappingMatches() {
        var matches = detector.detect("4111111111111111 ABCDE1234F");
        assertThat(matches).hasSize(2);
        assertThat(matches).noneMatch(match ->
                match.start() < 16 && match.end() > 17);
    }

    @Test
    void handlesNullAndBlankText() {
        assertThat(detector.detect(null)).isEmpty();
        assertThat(detector.detect("   ")).isEmpty();
    }
}
