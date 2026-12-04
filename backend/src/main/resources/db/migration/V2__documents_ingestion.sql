-- Ingestion bookkeeping: where the original file lives and what came out of it.
ALTER TABLE documents ADD COLUMN storage_path TEXT;
ALTER TABLE documents ADD COLUMN chunk_count INTEGER;
ALTER TABLE documents ADD COLUMN processed_at TIMESTAMPTZ;
