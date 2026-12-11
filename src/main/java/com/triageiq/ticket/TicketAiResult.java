package com.triageiq.ticket;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ticket_ai_results")
public class TicketAiResult {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(nullable = false)
    private String model;

    @Column(name = "masked_input", nullable = false)
    private String maskedInput;

    @Column(name = "raw_output")
    private String rawOutput;

    private Double confidence;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "input_tokens")
    private Integer inputTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    private String reasoning;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "pii_scrubbed", nullable = false)
    private boolean piiScrubbed;

    protected TicketAiResult() {}

    public TicketAiResult(UUID tenantId, UUID ticketId, String model, String maskedInput,
                          String rawOutput, Double confidence, long latencyMs,
                          Integer inputTokens, Integer outputTokens, String reasoning) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.ticketId = ticketId;
        this.model = model;
        this.maskedInput = maskedInput;
        this.rawOutput = rawOutput;
        this.confidence = confidence;
        this.latencyMs = latencyMs;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.reasoning = reasoning;
        this.createdAt = Instant.now();
        this.piiScrubbed = true;
    }

    public void scrubPii(String safeRawOutput, String safeReasoning) {
        this.rawOutput = safeRawOutput;
        this.reasoning = safeReasoning;
        this.piiScrubbed = true;
    }

    public String rawOutput() { return rawOutput; }
    public String reasoning() { return reasoning; }
}
