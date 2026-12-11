package com.triageiq.routing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import com.triageiq.ticket.Category;

@Entity
@Table(name = "teams")
public class Team {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String category;

    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Team() {}

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public String name() { return name; }
    public String category() { return category; }
}
