package com.triageiq.pipeline;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ticket_pipeline_requests")
public class TicketPipelineRequest {
    private static final int MAX_ATTEMPTS = 5;

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TicketPipelineRequest() {}

    public TicketPipelineRequest(UUID tenantId, UUID ticketId) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.ticketId = ticketId;
        this.status = "PENDING";
        this.attempts = 0;
        this.nextAttemptAt = Instant.now();
        this.createdAt = this.nextAttemptAt;
        this.updatedAt = this.nextAttemptAt;
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public UUID ticketId() { return ticketId; }
    public int attempts() { return attempts; }
    public String status() { return status; }

    public void markProcessing() {
        status = "PROCESSING";
        attempts++;
        nextAttemptAt = Instant.now().plus(Duration.ofMinutes(15));
        updatedAt = Instant.now();
    }

    public boolean markFailure(String errorType) {
        lastError = errorType;
        updatedAt = Instant.now();
        if (attempts >= MAX_ATTEMPTS) {
            status = "FAILED";
            return true;
        }
        status = "RETRY";
        long delaySeconds = Math.min(300, 1L << attempts);
        nextAttemptAt = Instant.now().plusSeconds(delaySeconds);
        return false;
    }

    public void markCompleted() {
        status = "COMPLETED";
        lastError = null;
        updatedAt = Instant.now();
    }
}
