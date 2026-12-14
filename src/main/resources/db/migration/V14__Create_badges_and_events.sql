CREATE TABLE badges (
    id UUID PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    deleted_at TIMESTAMP,
    code VARCHAR(64) NOT NULL CHECK (code ~ '^[A-Z][A-Z0-9_]*$'),
    name VARCHAR(100) NOT NULL CHECK (BTRIM(name) <> ''),
    description TEXT,
    icon_path VARCHAR(255),
    color VARCHAR(7) CHECK (color ~ '^#[0-9a-fA-F]{6}$'),
    rule VARCHAR(32) NOT NULL CHECK (rule IN ('MANUAL', 'TOP_PLAYER', 'TOP_DEMON', 'TEN_MAIN_LIST'))
);
CREATE UNIQUE INDEX uq_badges_active_code ON badges (code) WHERE deleted_at IS NULL;

CREATE TABLE player_badges (
    player_id UUID NOT NULL REFERENCES players (id),
    badge_id UUID NOT NULL REFERENCES badges (id),
    PRIMARY KEY (player_id, badge_id)
);
CREATE INDEX idx_player_badges_badge ON player_badges (badge_id);

INSERT INTO badges (id, created_at, updated_at, code, name, description, color, rule) VALUES
    ('bd000000-0000-0000-0000-000000000001', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
     'TOP_PLAYER', 'Top Player', 'Currently ranked first on the leaderboard.', '#E5B54A', 'TOP_PLAYER'),
    ('bd000000-0000-0000-0000-000000000002', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
     'TOP_DEMON', 'Hardest Level Victor', 'Accepted 100% completion of the current number one demon.', '#DE5B4C', 'TOP_DEMON'),
    ('bd000000-0000-0000-0000-000000000003', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
     'TEN_MAIN_LIST', 'Ten Main List Demons', 'Accepted 100% completions of at least ten current main list demons.',
     '#4C9F91', 'TEN_MAIN_LIST');

CREATE TABLE community_events (
    id UUID PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    deleted_at TIMESTAMP,
    title_bg VARCHAR(200) NOT NULL CHECK (BTRIM(title_bg) <> ''),
    title_en VARCHAR(200) NOT NULL CHECK (BTRIM(title_en) <> ''),
    description_bg TEXT,
    description_en TEXT,
    demon_id UUID REFERENCES demons (id),
    badge_id UUID REFERENCES badges (id),
    started_at TIMESTAMP NOT NULL,
    ends_at TIMESTAMP NOT NULL,
    active BOOLEAN NOT NULL,
    CONSTRAINT chk_event_dates CHECK (ends_at > started_at)
);
CREATE INDEX idx_events_public ON community_events (active, started_at DESC, id) WHERE deleted_at IS NULL;
CREATE INDEX idx_events_demon ON community_events (demon_id);
CREATE INDEX idx_events_badge ON community_events (badge_id);
