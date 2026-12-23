CREATE TABLE map_packs (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL CHECK (LENGTH(TRIM(name)) > 0),
    color VARCHAR(7) NOT NULL CHECK (color ~ '^#[0-9A-Fa-f]{6}$')
);

CREATE TABLE map_pack_levels (
    map_pack_id UUID NOT NULL REFERENCES map_packs (id) ON DELETE CASCADE,
    demon_id UUID NOT NULL REFERENCES demons (id),
    display_order INTEGER NOT NULL CHECK (display_order BETWEEN 1 AND 20),
    PRIMARY KEY (map_pack_id, demon_id),
    UNIQUE (map_pack_id, display_order)
);

CREATE INDEX idx_map_packs_name_id ON map_packs (LOWER(name), id);
CREATE INDEX idx_map_pack_levels_demon_id ON map_pack_levels (demon_id, map_pack_id);
CREATE INDEX idx_records_map_pack_clears ON record_submissions (holder_id, demon_id)
    WHERE deleted_at IS NULL AND status = 'ACCEPTED' AND progress = 100;
