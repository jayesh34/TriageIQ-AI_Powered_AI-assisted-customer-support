ALTER TABLE users
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0
        CHECK (token_version >= 0);

CREATE TABLE company_signup_requests (
    id UUID PRIMARY KEY,
    tenant_name VARCHAR(255) NOT NULL,
    tenant_slug VARCHAR(100) NOT NULL,
    admin_name VARCHAR(255) NOT NULL,
    admin_email VARCHAR(255) NOT NULL,
    admin_password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE email_action_tokens (
    token_hash CHAR(64) PRIMARY KEY,
    purpose VARCHAR(32) NOT NULL,
    user_id UUID REFERENCES users(id),
    company_signup_id UUID REFERENCES company_signup_requests(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_email_action_token_purpose
        CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD', 'INVITATION')),
    CONSTRAINT ck_email_action_token_subject
        CHECK ((user_id IS NOT NULL AND company_signup_id IS NULL)
            OR (user_id IS NULL AND company_signup_id IS NOT NULL)),
    CONSTRAINT ck_email_action_token_registration_purpose
        CHECK (company_signup_id IS NULL OR purpose = 'VERIFY_EMAIL')
);

CREATE INDEX idx_email_action_tokens_user_purpose
    ON email_action_tokens (user_id, purpose, expires_at)
    WHERE consumed_at IS NULL;

CREATE TABLE webhook_integrations (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    source VARCHAR(16) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    secret_encrypted BYTEA NOT NULL,
    created_by UUID NOT NULL REFERENCES users(id),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_webhook_integration_source
        CHECK (source IN ('EMAIL', 'CRM')),
    CONSTRAINT uq_webhook_integration_tenant_source
        UNIQUE (tenant_id, source),
    CONSTRAINT uq_webhook_integration_tenant_id
        UNIQUE (tenant_id, id)
);

CREATE TABLE webhook_event_receipts (
    tenant_id UUID NOT NULL,
    integration_id UUID NOT NULL,
    event_id VARCHAR(255) NOT NULL,
    ticket_id UUID,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (integration_id, event_id),
    CONSTRAINT fk_webhook_receipt_integration
        FOREIGN KEY (tenant_id, integration_id)
        REFERENCES webhook_integrations (tenant_id, id),
    CONSTRAINT fk_webhook_receipt_ticket
        FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES tickets (tenant_id, id)
);
