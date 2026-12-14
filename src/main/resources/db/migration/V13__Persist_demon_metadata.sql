ALTER TABLE demons ADD COLUMN length VARCHAR(32)
    CHECK (length IN ('TINY', 'SHORT', 'MEDIUM', 'LONG', 'XL', 'PLATFORMER'));
ALTER TABLE demons ADD COLUMN duration_label VARCHAR(64);
ALTER TABLE demons ADD COLUMN game_version INTEGER CHECK (game_version >= 1);
CREATE INDEX idx_demons_recent ON demons (created_at DESC, id) WHERE deleted_at IS NULL;
CREATE INDEX idx_records_public_completion ON record_submissions (demon_id, created_at, id)
    WHERE deleted_at IS NULL AND status = 'ACCEPTED';
