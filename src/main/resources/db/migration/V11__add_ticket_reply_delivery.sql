ALTER TABLE tickets
    ADD COLUMN customer_email_masked VARCHAR(255),
    ADD COLUMN customer_email_original BYTEA;

CREATE UNIQUE INDEX uq_draft_replies_tenant_ticket_id
    ON draft_replies (tenant_id, ticket_id, id);

CREATE TABLE ticket_reply_deliveries (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    ticket_id UUID NOT NULL,
    draft_id UUID NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_error VARCHAR(255),
    sent_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_ticket_reply_delivery_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'RETRY', 'SENT', 'FAILED')),
    CONSTRAINT uq_ticket_reply_delivery_draft
        UNIQUE (tenant_id, draft_id),
    CONSTRAINT fk_ticket_reply_delivery_ticket_tenant
        FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES tickets (tenant_id, id) NOT VALID,
    CONSTRAINT fk_ticket_reply_delivery_draft_tenant
        FOREIGN KEY (tenant_id, ticket_id, draft_id)
        REFERENCES draft_replies (tenant_id, ticket_id, id) NOT VALID
);

CREATE INDEX idx_ticket_reply_deliveries_ready
    ON ticket_reply_deliveries (status, next_attempt_at, created_at);
