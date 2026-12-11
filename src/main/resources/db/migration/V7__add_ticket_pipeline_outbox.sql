CREATE TABLE ticket_pipeline_requests (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    ticket_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_error VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_ticket_pipeline_request_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'RETRY', 'COMPLETED', 'FAILED')),
    CONSTRAINT fk_ticket_pipeline_request_ticket_tenant
        FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES tickets (tenant_id, id) NOT VALID
);

CREATE INDEX idx_ticket_pipeline_requests_ready
    ON ticket_pipeline_requests (status, next_attempt_at, created_at);
