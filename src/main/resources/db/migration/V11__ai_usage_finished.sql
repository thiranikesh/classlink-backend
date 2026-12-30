-- Null while the request runs. If the server stops during one, it is not counted after a few minutes.
ALTER TABLE ai_usage ADD COLUMN finished_at DATETIME(6) NULL AFTER tokens_out;
UPDATE ai_usage SET finished_at = created_at;
