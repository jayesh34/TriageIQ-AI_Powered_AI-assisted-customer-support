package com.triageiq.security;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String role;

    private boolean active;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected User() {}

    public User(UUID tenantId, String email, String passwordHash, String fullName, String role) {
        this(tenantId, email, passwordHash, fullName, role, true, true);
    }

    public User(UUID tenantId, String email, String passwordHash, String fullName, String role,
                boolean active, boolean emailVerified) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.active = active;
        this.emailVerified = emailVerified;
        this.createdAt = Instant.now();
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public String email() { return email; }
    public String passwordHash() { return passwordHash; }
    public String fullName() { return fullName; }
    public String role() { return role; }
    public boolean active() { return active; }
    public boolean emailVerified() { return emailVerified; }
    public int tokenVersion() { return tokenVersion; }
    public Instant createdAt() { return createdAt; }

    public void verifyEmail() {
        this.emailVerified = true;
        this.active = true;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
        this.tokenVersion++;
    }

    public void setActive(boolean active) {
        if (this.active != active) {
            this.tokenVersion++;
        }
        this.active = active;
    }

    public void setRole(String role) {
        if (!this.role.equals(role)) {
            this.tokenVersion++;
        }
        this.role = role;
    }
}
