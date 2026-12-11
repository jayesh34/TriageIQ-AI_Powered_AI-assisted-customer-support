ALTER TABLE ticket_ai_results
    ADD COLUMN pii_scrubbed BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE ticket_ai_results result
SET tenant_id = ticket.tenant_id
FROM tickets ticket
WHERE result.ticket_id = ticket.id
  AND result.tenant_id <> ticket.tenant_id;

UPDATE draft_replies draft
SET tenant_id = ticket.tenant_id
FROM tickets ticket
WHERE draft.ticket_id = ticket.id
  AND draft.tenant_id <> ticket.tenant_id;

UPDATE pii_token_vault token
SET tenant_id = ticket.tenant_id
FROM tickets ticket
WHERE token.ticket_id = ticket.id
  AND token.tenant_id <> ticket.tenant_id;

UPDATE audit_logs audit_entry
SET tenant_id = ticket.tenant_id
FROM tickets ticket
WHERE audit_entry.ticket_id = ticket.id
  AND audit_entry.tenant_id <> ticket.tenant_id;

UPDATE draft_replies draft
SET approved_by = NULL
WHERE draft.approved_by IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM users user_row
      WHERE user_row.id = draft.approved_by
        AND user_row.tenant_id = draft.tenant_id
  );

UPDATE audit_logs audit_entry
SET actor_user_id = NULL
WHERE audit_entry.actor_user_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM users user_row
      WHERE user_row.id = audit_entry.actor_user_id
        AND user_row.tenant_id = audit_entry.tenant_id
  );

ALTER TABLE ticket_ai_results
    ADD CONSTRAINT fk_ticket_ai_results_ticket_tenant
        FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES tickets (tenant_id, id) NOT VALID;

ALTER TABLE draft_replies
    ADD CONSTRAINT fk_draft_replies_ticket_tenant
        FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES tickets (tenant_id, id) NOT VALID,
    ADD CONSTRAINT fk_draft_replies_approved_by_tenant
        FOREIGN KEY (tenant_id, approved_by)
        REFERENCES users (tenant_id, id) NOT VALID;

ALTER TABLE pii_token_vault
    ADD CONSTRAINT fk_pii_token_vault_ticket_tenant
        FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES tickets (tenant_id, id) NOT VALID;

ALTER TABLE audit_logs
    ADD CONSTRAINT fk_audit_logs_ticket_tenant
        FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES tickets (tenant_id, id) NOT VALID,
    ADD CONSTRAINT fk_audit_logs_actor_tenant
        FOREIGN KEY (tenant_id, actor_user_id)
        REFERENCES users (tenant_id, id) NOT VALID;
