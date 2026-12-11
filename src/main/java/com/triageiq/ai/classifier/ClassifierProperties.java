package com.triageiq.ai.classifier;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "triageiq.llm")
public record ClassifierProperties(String provider) {}
