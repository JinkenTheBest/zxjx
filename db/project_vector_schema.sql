-- PostgreSQL + pgvector schema for ERP AI retrieval.
-- Business data remains in MySQL; this database stores AI retrieval chunks only.

CREATE EXTENSION IF NOT EXISTS vector;

-- Vector rows are rebuildable from MySQL business sources. Drop only the old
-- incompatible vector store; never touch source business tables.
DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM pg_attribute a
    JOIN pg_class c ON c.oid = a.attrelid
    JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE n.nspname = current_schema()
      AND c.relname = 'ai_knowledge_chunk'
      AND a.attname = 'embedding'
      AND format_type(a.atttypid, a.atttypmod) <> 'vector(1024)'
  ) THEN
    DROP TABLE ai_knowledge_chunk;
    DROP TABLE ai_knowledge_document;
  END IF;
END $$;

CREATE TABLE IF NOT EXISTS ai_knowledge_document (
  id BIGSERIAL PRIMARY KEY,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  project_id BIGINT NOT NULL,
  object_type VARCHAR(64) NOT NULL,
  object_id BIGINT NOT NULL,
  document_title VARCHAR(255) NOT NULL,
  source_hash VARCHAR(128) NOT NULL,
  embedding_model VARCHAR(128) NOT NULL,
  metadata JSONB NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE (tenant_id, project_id, object_type, object_id, source_hash, embedding_model),
  UNIQUE (id, tenant_id, project_id, object_type, object_id, source_hash, embedding_model)
);

CREATE INDEX IF NOT EXISTS idx_ai_doc_project_object
  ON ai_knowledge_document (tenant_id, project_id, object_type, object_id);

CREATE TABLE IF NOT EXISTS ai_knowledge_chunk (
  id BIGSERIAL PRIMARY KEY,
  document_id BIGINT NOT NULL,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  project_id BIGINT NOT NULL,
  object_type VARCHAR(64) NOT NULL,
  object_id BIGINT NOT NULL,
  source_hash VARCHAR(128) NOT NULL,
  embedding_model VARCHAR(128) NOT NULL,
  chunk_no INT NOT NULL,
  content TEXT NOT NULL,
  token_count INT NULL,
  embedding vector(1024) NOT NULL,
  metadata JSONB NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE (document_id, chunk_no),
  CONSTRAINT fk_ai_chunk_document_scope FOREIGN KEY
    (document_id, tenant_id, project_id, object_type, object_id, source_hash, embedding_model)
    REFERENCES ai_knowledge_document
    (id, tenant_id, project_id, object_type, object_id, source_hash, embedding_model)
    ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_ai_chunk_project_object
  ON ai_knowledge_chunk (tenant_id, project_id, object_type, object_id);

CREATE INDEX IF NOT EXISTS idx_ai_chunk_embedding
  ON ai_knowledge_chunk
  USING ivfflat (embedding vector_cosine_ops)
  WITH (lists = 100);
