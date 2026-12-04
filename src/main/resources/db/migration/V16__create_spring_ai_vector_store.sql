-- =========================================================================
-- V16: SPRING AI PGVECTOR STORE TABLE & HNSW COSINE INDEX (768 DIMENSIONS)
-- Matches official org.springframework.ai.vectorstore.pgvector.PgVectorStore (2.0.1)
-- Compatible with Ollama nomic-embed-text (768 dims)
-- =========================================================================

CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS hstore;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE IF NOT EXISTS vector_store (
    id uuid DEFAULT uuid_generate_v4() PRIMARY KEY,
    content text,
    metadata json,
    embedding vector(768)
);

CREATE INDEX IF NOT EXISTS spring_ai_vector_index
ON vector_store USING HNSW (embedding vector_cosine_ops);
