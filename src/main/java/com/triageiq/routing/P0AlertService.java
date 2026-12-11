package com.triageiq.routing;

import java.util.Map;
import java.util.UUID;
import java.time.Duration;
import org.springframework.boot.web.client.RestTemplateBuilder;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class P0AlertService {
    private static final Logger log = LoggerFactory.getLogger(P0AlertService.class);

    private final RestTemplate restTemplate;
    private final String webhookUrl;
    private final MeterRegistry meterRegistry;

    public P0AlertService(
            @Value("${triageiq.alerts.p0-webhook-url:}") String webhookUrl,
            RestTemplateBuilder restTemplateBuilder,
            MeterRegistry meterRegistry) {
        this.webhookUrl = webhookUrl;
        this.meterRegistry = meterRegistry;
        this.restTemplate = restTemplateBuilder
                .setConnectTimeout(Duration.ofSeconds(2))
                .setReadTimeout(Duration.ofSeconds(5))
                .build();
    }

    public void alert(UUID tenantId, UUID ticketId, String subject) {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            return;
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> payload = Map.of(
                "text", "TriageIQ P0 alert",
                "tenantId", tenantId.toString(),
                "ticketId", ticketId.toString());
        try {
            restTemplate.postForEntity(
                    webhookUrl, new HttpEntity<>(payload, headers), String.class);
            meterRegistry.counter("triageiq.alert.delivery", "outcome", "sent").increment();
        } catch (org.springframework.web.client.RestClientException exception) {
            meterRegistry.counter("triageiq.alert.delivery", "outcome", "failed").increment();
            log.error("P0 alert delivery failed (type={})",
                    exception.getClass().getSimpleName());
        }
    }
}
