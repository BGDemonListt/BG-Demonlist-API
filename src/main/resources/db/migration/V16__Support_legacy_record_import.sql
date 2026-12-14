ALTER TABLE record_submissions ADD COLUMN legacy_imported BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE record_submissions ALTER COLUMN raw_footage_url DROP NOT NULL;
ALTER TABLE record_submissions ADD CONSTRAINT chk_records_raw_footage_required
    CHECK (legacy_imported OR raw_footage_url IS NOT NULL);
-- The existing non-blank check still applies to every non-null raw-footage value.

CREATE TABLE legacy_seed_runs (
    import_id VARCHAR(64) PRIMARY KEY CHECK (BTRIM(import_id) <> ''),
    input_digest VARCHAR(64) NOT NULL CHECK (input_digest ~ '^[0-9a-f]{64}$'),
    plan_digest VARCHAR(64) NOT NULL CHECK (plan_digest ~ '^[0-9a-f]{64}$'),
    applied_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
