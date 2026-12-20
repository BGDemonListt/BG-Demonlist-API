ALTER TABLE players ADD COLUMN beat_top_demon BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE players p SET beat_top_demon = TRUE
WHERE p.deleted_at IS NULL AND EXISTS (
    SELECT 1 FROM record_submissions r JOIN demons d ON d.id = r.demon_id
    WHERE r.holder_id = p.id AND r.deleted_at IS NULL AND r.status = 'ACCEPTED' AND r.progress = 100
      AND d.deleted_at IS NULL AND d.position = 1
);

CREATE TABLE discord_role_rules (
    guild_id VARCHAR(20) NOT NULL,
    role_id VARCHAR(20) NOT NULL,
    min_points NUMERIC(18, 8) CHECK (min_points > 0),
    max_rank INTEGER CHECK (max_rank > 0),
    top_demon BOOLEAN NOT NULL,
    PRIMARY KEY (guild_id, role_id)
);

CREATE TABLE discord_record_decisions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id UUID NOT NULL,
    player_id UUID NOT NULL,
    discord_id VARCHAR(20) NOT NULL,
    linked_at TIMESTAMP NOT NULL,
    level_title VARCHAR(255) NOT NULL,
    progress INTEGER NOT NULL,
    status VARCHAR(50) NOT NULL CHECK (status IN ('ACCEPTED', 'REJECTED')),
    decided_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    available_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    attempts INTEGER NOT NULL DEFAULT 0,
    lease_id UUID,
    outcome VARCHAR(20) CHECK (outcome IN ('SENT', 'UNREACHABLE', 'UNLINKED'))
);

CREATE INDEX idx_discord_decisions_pending ON discord_record_decisions (available_at, id) WHERE outcome IS NULL;
CREATE INDEX idx_discord_decisions_retention ON discord_record_decisions (decided_at);

CREATE FUNCTION queue_discord_record_decision() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO discord_record_decisions (user_id, player_id, discord_id, linked_at, level_title, progress, status)
    SELECT u.id, p.id, u.discord_id, u.discord_linked_at, d.level_title, NEW.progress, NEW.status
    FROM users u
    JOIN players p ON p.id = u.player_id AND p.deleted_at IS NULL
    JOIN demons d ON d.id = NEW.demon_id AND d.deleted_at IS NULL
    WHERE p.id = NEW.holder_id AND u.deleted_at IS NULL AND u.enabled
      AND u.discord_id ~ '^[1-9][0-9]{16,19}$' AND u.discord_linked_at IS NOT NULL;
    RETURN NEW;
END;
$$;

CREATE TRIGGER discord_record_decision
AFTER UPDATE OF status ON record_submissions FOR EACH ROW
WHEN (OLD.status IS DISTINCT FROM NEW.status AND NEW.status IN ('ACCEPTED', 'REJECTED') AND NEW.deleted_at IS NULL)
EXECUTE FUNCTION queue_discord_record_decision();
