package com.triageiq.routing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "routing_rules")
public class RoutingRule {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String category;

    @Column(name = "team_id", nullable = false)
    private UUID teamId;

    private String priority;
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RoutingRule() {}

    public RoutingRule(UUID tenantId, String category, UUID teamId, String priority) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.category = category;
        this.teamId = teamId;
        this.priority = priority;
        this.enabled = true;
        this.createdAt = Instant.now();
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public String category() { return category; }
    public UUID teamId() { return teamId; }
    public String priority() { return priority; }
    public boolean enabled() { return enabled; }
}
