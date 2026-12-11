ALTER TABLE tickets
    ADD COLUMN subject_original BYTEA;

ALTER TABLE tickets
    ALTER COLUMN subject TYPE TEXT;

ALTER TABLE draft_replies
    ADD COLUMN approved_draft_encrypted BYTEA;
