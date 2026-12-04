-- Coarse status (PENDING/READY/FAILED) says whether ingestion is over; the stage says where it is.
-- Declared order is the pipeline order: the UI renders one step per value.
ALTER TABLE documents ADD COLUMN stage TEXT NOT NULL DEFAULT 'UPLOADED';

-- Best effort for rows that predate the column: a READY document went through every stage.
UPDATE documents SET stage = 'READY' WHERE status = 'READY';
