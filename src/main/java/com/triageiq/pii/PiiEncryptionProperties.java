package com.triageiq.pii;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "triageiq.encryption")
public record PiiEncryptionProperties(String aesGcmKey) {}
