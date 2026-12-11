package com.triageiq.ai.rag;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "triageiq.rag")
@Validated
public record RagProperties(
        @Positive int topK,
        @DecimalMin("0.0") @DecimalMax("1.0") double threshold) {}
