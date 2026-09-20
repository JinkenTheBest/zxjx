DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_catalog.pg_extension WHERE extname = 'vector') THEN
    RAISE EXCEPTION 'O13 pgvector verification failed: vector extension missing';
  END IF;

  IF (
    SELECT COUNT(*)
    FROM information_schema.tables
    WHERE table_schema = current_schema()
      AND table_name IN ('ai_knowledge_document', 'ai_knowledge_chunk')
  ) <> 2 THEN
    RAISE EXCEPTION 'O13 pgvector verification failed: required table missing';
  END IF;

  IF NOT EXISTS (
    SELECT 1
    FROM pg_catalog.pg_attribute a
    JOIN pg_catalog.pg_class c ON c.oid = a.attrelid
    JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
    WHERE n.nspname = current_schema()
      AND c.relname = 'ai_knowledge_chunk'
      AND a.attname = 'embedding'
      AND format_type(a.atttypid, a.atttypmod) = 'vector(1024)'
  ) THEN
    RAISE EXCEPTION 'O13 pgvector verification failed: embedding shape mismatch';
  END IF;
END $$;
