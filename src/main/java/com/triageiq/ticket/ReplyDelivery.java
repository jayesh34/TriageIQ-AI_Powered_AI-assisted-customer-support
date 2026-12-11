package com.triageiq.ticket;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ticket_reply_deliveries")
public class ReplyDelivery {
    private static final int MAX_ATTEMPTS = 5;

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "draft_id", nullable = false)
    private UUID draftId;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_type", nullable = false, length = 32)
    private ReplyDeliveryType deliveryType;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ReplyDelivery() {}

    public ReplyDelivery(UUID tenantId, UUID ticketId, UUID draftId) {
        this(tenantId, ticketId, draftId, ReplyDeliveryType.AGENT_APPROVED);
    }

    public ReplyDelivery(UUID tenantId, UUID ticketId, UUID draftId,
                         ReplyDeliveryType deliveryType) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.ticketId = ticketId;
        this.draftId = draftId;
        this.deliveryType = deliveryType;
        this.status = "PENDING";
        this.attempts = 0;
        this.nextAttemptAt = Instant.now();
        this.createdAt = this.nextAttemptAt;
        this.updatedAt = this.nextAttemptAt;
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public UUID ticketId() { return ticketId; }
    public UUID draftId() { return draftId; }
    public ReplyDeliveryType deliveryType() { return deliveryType; }
    public int attempts() { return attempts; }
    public String status() { return status; }

    public void markProcessing() {
        status = "PROCESSING";
        attempts++;
        nextAttemptAt = Instant.now().plus(Duration.ofMinutes(15));
        updatedAt = Instant.now();
    }

    public void markSent() {
        status = "SENT";
        sentAt = Instant.now();
        lastError = null;
        updatedAt = sentAt;
    }

    public boolean markFailure(String errorType) {
        lastError = errorType;
        updatedAt = Instant.now();
        if (attempts >= MAX_ATTEMPTS) {
            status = "FAILED";
            return true;
        }
        status = "RETRY";
        nextAttemptAt = Instant.now().plusSeconds(Math.min(300, 1L << attempts));
        return false;
    }
}
