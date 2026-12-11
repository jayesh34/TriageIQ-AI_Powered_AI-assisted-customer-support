package com.triageiq.ticket;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "draft_replies")
public class DraftReply {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "masked_draft", nullable = false)
    private String maskedDraft;

    @Column(name = "approved_draft")
    private String approvedDraft;

    @Column(name = "approved_draft_encrypted")
    private byte[] approvedDraftEncrypted;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String citations;

    @Column(nullable = false)
    private String status;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DraftReply() {}

    public DraftReply(UUID tenantId, UUID ticketId, String maskedDraft) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.ticketId = ticketId;
        this.maskedDraft = maskedDraft;
        this.citations = "[]";
        this.status = "PENDING_REVIEW";
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public UUID ticketId() { return ticketId; }
    public String maskedDraft() { return maskedDraft; }
    public String legacyApprovedDraft() { return approvedDraft; }
    public byte[] approvedDraftEncrypted() { return approvedDraftEncrypted; }
    public String status() { return status; }

    public void approve(UUID actorId, byte[] encryptedApprovedDraft) {
        if (!"PENDING_REVIEW".equals(status)) {
            throw new IllegalStateException("Only a pending draft can be approved");
        }
        this.approvedDraft = null;
        this.approvedDraftEncrypted = encryptedApprovedDraft;
        this.approvedBy = actorId;
        this.status = "APPROVED";
        this.updatedAt = Instant.now();
    }

    public void migrateLegacyApprovedDraft(byte[] encryptedApprovedDraft) {
        this.approvedDraft = null;
        this.approvedDraftEncrypted = encryptedApprovedDraft;
        this.updatedAt = Instant.now();
    }

    public void setCitations(String citations) {
        this.citations = citations;
        this.updatedAt = Instant.now();
    }
}
