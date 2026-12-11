package com.triageiq.pipeline;

import com.triageiq.ticket.Category;
import java.util.Objects;

public record TriageResult(
        Sentiment sentiment,
        int urgencyScore,
        Category category,
        boolean standardIssue,
        double confidence,
        String reasoning
) {
    public TriageResult {
        Objects.requireNonNull(sentiment, "sentiment is required");
        Objects.requireNonNull(category, "category is required");
        if (urgencyScore < 0 || urgencyScore > 10) {
            throw new IllegalArgumentException("urgencyScore must be between 0 and 10");
        }
        if (!Double.isFinite(confidence) || confidence < 0 || confidence > 1) {
            throw new IllegalArgumentException("confidence must be between 0 and 1");
        }
        if (reasoning == null || reasoning.length() > 4_000) {
            throw new IllegalArgumentException(
                    "reasoning must be present and at most 4000 characters");
        }
    }
}
