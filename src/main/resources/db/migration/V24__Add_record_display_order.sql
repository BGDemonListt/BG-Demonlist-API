ALTER TABLE record_submissions
    ADD COLUMN display_position INTEGER CHECK (display_position > 0);

ALTER TABLE demons
    ADD COLUMN record_order_revision BIGINT NOT NULL DEFAULT 0;
