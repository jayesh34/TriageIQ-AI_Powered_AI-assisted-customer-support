package com.triageiq.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "audit_logs")
public class AuditLog {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Column(name = "ticket_id")
    private UUID ticketId;

    @Column(nullable = false)
    private String action;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String details;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuditLog() {}

    public AuditLog(UUID tenantId, UUID actorUserId, UUID ticketId, String action, String details) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.actorUserId = actorUserId;
        this.ticketId = ticketId;
        this.action = action;
        this.details = details;
        this.createdAt = Instant.now();
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public UUID actorUserId() { return actorUserId; }
    public UUID ticketId() { return ticketId; }
    public String action() { return action; }
    public String details() { return details; }
    public Instant createdAt() { return createdAt; }
}
