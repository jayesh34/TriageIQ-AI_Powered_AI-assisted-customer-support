package com.triageiq.pipeline;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.triageiq.ticket.Category;
import org.junit.jupiter.api.Test;

class TriageResultTest {
    @Test
    void acceptsCommonModelSentimentAlias() throws Exception {
        Sentiment sentiment = new ObjectMapper().readValue("\"ANGER\"", Sentiment.class);

        org.assertj.core.api.Assertions.assertThat(sentiment).isEqualTo(Sentiment.ANGRY);
    }

    @Test
    void rejectsInvalidConfidenceAndUrgencyFromModelOutput() {
        assertThatThrownBy(() -> new TriageResult(
                Sentiment.NEUTRAL, 5, Category.GENERAL, true, Double.NaN, "reason"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confidence");
        assertThatThrownBy(() -> new TriageResult(
                Sentiment.NEUTRAL, 11, Category.GENERAL, true, 0.8, "reason"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("urgencyScore");
    }

    @Test
    void rejectsMissingOrExcessivelyLongReasoning() {
        assertThatThrownBy(() -> new TriageResult(
                Sentiment.NEUTRAL, 5, Category.GENERAL, true, 0.8, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reasoning");
        assertThatThrownBy(() -> new TriageResult(
                Sentiment.NEUTRAL, 5, Category.GENERAL, true, 0.8, "x".repeat(4_001)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reasoning");
    }
}
