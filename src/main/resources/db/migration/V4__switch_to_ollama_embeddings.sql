DROP INDEX IF EXISTS idx_vector_store_embedding_hnsw;

DELETE FROM vector_store;

ALTER TABLE vector_store DROP COLUMN embedding;
ALTER TABLE vector_store ADD COLUMN embedding vector(768);

CREATE INDEX idx_vector_store_embedding_hnsw
    ON vector_store USING hnsw (embedding vector_cosine_ops);
