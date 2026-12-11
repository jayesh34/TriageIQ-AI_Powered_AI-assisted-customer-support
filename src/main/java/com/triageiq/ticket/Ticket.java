package com.triageiq.ticket;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import com.triageiq.pipeline.Sentiment;

@Entity
@Table(name = "tickets")
public class Ticket {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "customer_ref")
    private String customerRef;

    @Column(name = "customer_ref_original")
    private byte[] customerRefOriginal;

    @Column(name = "customer_email_masked")
    private String customerEmailMasked;

    @Column(name = "customer_email_original")
    private byte[] customerEmailOriginal;

    @Column(nullable = false, columnDefinition = "text")
    private String subject;

    @Column(name = "subject_original")
    private byte[] subjectOriginal;

    @Column(name = "body_original")
    private byte[] bodyOriginal;

    @Column(name = "body_masked", nullable = false)
    private String bodyMasked;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketStatus status;

    @Enumerated(EnumType.STRING)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    private Category category;

    @Enumerated(EnumType.STRING)
    private Sentiment sentiment;

    @Column(name = "urgency_score")
    private Integer urgencyScore;

    @Column(name = "ai_confidence")
    private Double aiConfidence;

    @Column(name = "assigned_team_id")
    private UUID assignedTeamId;

    @Column(name = "assigned_agent_id")
    private UUID assignedAgentId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Ticket() {}

    public Ticket(UUID tenantId, UUID createdBy, String customerRef,
                  byte[] customerRefOriginal, String customerEmailMasked,
                  byte[] customerEmailOriginal, String subject, byte[] subjectOriginal,
                  byte[] bodyOriginal, String bodyMasked) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.createdBy = createdBy;
        this.customerRef = customerRef;
        this.customerRefOriginal = customerRefOriginal;
        this.customerEmailMasked = customerEmailMasked;
        this.customerEmailOriginal = customerEmailOriginal;
        this.subject = subject;
        this.subjectOriginal = subjectOriginal;
        this.bodyOriginal = bodyOriginal;
        this.bodyMasked = bodyMasked;
        this.status = TicketStatus.TRIAGING;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public UUID createdBy() { return createdBy; }
    public String customerRef() { return customerRef; }
    public byte[] customerRefOriginal() { return customerRefOriginal; }
    public String customerEmailMasked() { return customerEmailMasked; }
    public byte[] customerEmailOriginal() { return customerEmailOriginal; }
    public String subject() { return subject; }
    public byte[] subjectOriginal() { return subjectOriginal; }
    public byte[] bodyOriginal() { return bodyOriginal; }
    public String bodyMasked() { return bodyMasked; }
    public TicketStatus status() { return status; }
    public Priority priority() { return priority; }
    public Category category() { return category; }
    public Sentiment sentiment() { return sentiment; }
    public Integer urgencyScore() { return urgencyScore; }
    public Double aiConfidence() { return aiConfidence; }
    public UUID assignedTeamId() { return assignedTeamId; }
    public UUID assignedAgentId() { return assignedAgentId; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }

    public void applyTriage(TriageFields fields) {
        this.status = fields.status();
        this.priority = fields.priority();
        this.category = fields.category();
        this.sentiment = fields.sentiment();
        this.urgencyScore = fields.urgencyScore();
        this.aiConfidence = fields.aiConfidence();
        this.assignedTeamId = fields.assignedTeamId();
        this.assignedAgentId = fields.assignedAgentId();
        this.updatedAt = Instant.now();
    }

    public void assignTeam(UUID teamId) {
        this.assignedTeamId = teamId;
        this.updatedAt = Instant.now();
    }

    public void assignAgent(UUID agentId) {
        this.assignedAgentId = agentId;
        this.updatedAt = Instant.now();
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public void setBodyMasked(String bodyMasked) {
        this.bodyMasked = bodyMasked;
        this.updatedAt = Instant.now();
    }

    public void migrateLegacySubject(String maskedSubject, byte[] encryptedSubject) {
        this.subject = maskedSubject;
        this.subjectOriginal = encryptedSubject;
        this.updatedAt = Instant.now();
    }

    public void migrateLegacyCustomerRef(
            String maskedCustomerRef, byte[] encryptedCustomerRef) {
        this.customerRef = maskedCustomerRef;
        this.customerRefOriginal = encryptedCustomerRef;
        this.updatedAt = Instant.now();
    }

    public record TriageFields(TicketStatus status, Priority priority, Category category,
                               Sentiment sentiment, Integer urgencyScore, Double aiConfidence,
                               UUID assignedTeamId, UUID assignedAgentId) {}
}
