package com.triageiq.knowledge;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "knowledge_docs")
public class KnowledgeDoc {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String title;

    @Column(name = "source_type", nullable = false)
    private String sourceType;

    @Column(name = "source_uri")
    private String sourceUri;

    @Column(nullable = false)
    private String content;

    @Column(name = "indexed", nullable = false)
    private boolean indexed;

    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected KnowledgeDoc() {}

    public KnowledgeDoc(UUID tenantId, String title, String sourceType,
                        String sourceUri, String content) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.title = title;
        this.sourceType = sourceType;
        this.sourceUri = sourceUri;
        this.content = content;
        this.active = true;
        this.createdAt = Instant.now();
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public String title() { return title; }
    public String sourceType() { return sourceType; }
    public String sourceUri() { return sourceUri; }
    public String content() { return content; }
    public boolean indexed() { return indexed; }

    public void sanitizeSensitiveFields(
            String sanitizedTitle, String sanitizedSourceUri, String sanitizedContent) {
        this.title = sanitizedTitle;
        this.sourceUri = sanitizedSourceUri;
        this.content = sanitizedContent;
        this.indexed = false;
    }

    public void markIndexed() {
        this.indexed = true;
    }
}
