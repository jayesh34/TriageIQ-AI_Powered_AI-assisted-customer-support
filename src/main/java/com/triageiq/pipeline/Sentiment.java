package com.triageiq.pipeline;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Locale;

public enum Sentiment {
    ANGRY,
    NEGATIVE,
    NEUTRAL,
    POSITIVE;

    @JsonCreator
    public static Sentiment fromValue(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if ("ANGER".equals(normalized)) {
            return ANGRY;
        }
        return valueOf(normalized);
    }
}
