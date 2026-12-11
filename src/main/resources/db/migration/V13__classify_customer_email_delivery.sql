ALTER TABLE ticket_reply_deliveries
    ADD COLUMN delivery_type VARCHAR(32) NOT NULL DEFAULT 'AGENT_APPROVED',
    ADD CONSTRAINT ck_ticket_reply_delivery_type
        CHECK (delivery_type IN ('ACKNOWLEDGEMENT', 'AI_AUTO_REPLY', 'AGENT_APPROVED'));
