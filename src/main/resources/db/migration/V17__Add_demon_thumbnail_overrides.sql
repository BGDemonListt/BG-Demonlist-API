ALTER TABLE demons ADD COLUMN override_thumbnail VARCHAR(2048);
ALTER TABLE demons ADD COLUMN override_thumbnail_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE demons ADD CONSTRAINT chk_demons_override_thumbnail_url CHECK (
    override_thumbnail IS NULL OR (
        override_thumbnail = BTRIM(override_thumbnail)
        AND override_thumbnail ~* '^https?://[^[:space:]]+$'
    )
);
ALTER TABLE demons ADD CONSTRAINT chk_demons_override_thumbnail_enabled CHECK (
    NOT override_thumbnail_enabled OR override_thumbnail IS NOT NULL
);
