CREATE TABLE map_pack_tiers (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL CHECK (LENGTH(TRIM(name)) > 0),
    color VARCHAR(7) NOT NULL CHECK (color ~ '^#[0-9A-Fa-f]{6}$'),
    position INTEGER NOT NULL CHECK (position > 0),
    CONSTRAINT uq_map_pack_tier_position UNIQUE (position) DEFERRABLE INITIALLY IMMEDIATE
);

CREATE UNIQUE INDEX uq_map_pack_tier_name ON map_pack_tiers (LOWER(name));

-- Existing packs were approved for removal. Their memberships cascade.
DELETE FROM map_packs;

ALTER TABLE map_packs
    DROP COLUMN color,
    ADD COLUMN tier_id UUID NOT NULL REFERENCES map_pack_tiers (id) ON DELETE RESTRICT;

CREATE INDEX idx_map_packs_tier_name_id ON map_packs (tier_id, LOWER(name), id);
