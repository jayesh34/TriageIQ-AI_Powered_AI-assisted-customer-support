package com.triageiq.pii;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pii_token_vault")
public class PiiTokenVault {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "ticket_id")
    private UUID ticketId;

    @Column(nullable = false)
    private String token;

    @Column(name = "encrypted_value", nullable = false)
    private byte[] encryptedValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "pii_type", nullable = false)
    private PiiType piiType;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PiiTokenVault() {}

    public PiiTokenVault(UUID tenantId, UUID ticketId, String token, byte[] encryptedValue,
                         PiiType piiType, Instant expiresAt) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.ticketId = ticketId;
        this.token = token;
        this.encryptedValue = encryptedValue;
        this.piiType = piiType;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    public UUID tenantId() { return tenantId; }
    public UUID ticketId() { return ticketId; }
    public String token() { return token; }
    public byte[] encryptedValue() { return encryptedValue; }
    public PiiType piiType() { return piiType; }
    public Instant expiresAt() { return expiresAt; }
}
