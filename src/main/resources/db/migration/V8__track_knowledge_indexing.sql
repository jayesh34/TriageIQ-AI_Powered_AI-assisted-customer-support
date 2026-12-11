ALTER TABLE knowledge_docs
    ADD COLUMN indexed BOOLEAN NOT NULL DEFAULT FALSE;

DELETE FROM vector_store vectors
USING knowledge_docs docs
WHERE vectors.metadata ->> 'document_id' = docs.id::text;
