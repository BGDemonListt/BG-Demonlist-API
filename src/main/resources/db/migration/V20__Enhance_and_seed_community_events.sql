-- 1. Allow ongoing events without an end date + add banner/badge image fields
ALTER TABLE community_events
    ALTER COLUMN ends_at DROP NOT NULL;

ALTER TABLE community_events
    DROP CONSTRAINT chk_event_dates;

ALTER TABLE community_events
    ADD CONSTRAINT chk_event_dates CHECK (ends_at IS NULL OR ends_at > started_at);

ALTER TABLE community_events
    ADD COLUMN banner_image VARCHAR(2048),
    ADD COLUMN badge_image VARCHAR(255);

-- 2. Add missing manual badges for the monthly events
INSERT INTO badges (id, created_at, updated_at, code, name, description, icon_path, color, rule)
VALUES
    ('bd000000-0000-0000-0000-000000000004', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
     'EXTENDED_OF_THE_MONTH', 'Extended of the Month',
     'First player to beat the featured Extended Demon of the Month.',
     '/files/events/badge-extended.png', '#9B59B6', 'MANUAL'),
    ('bd000000-0000-0000-0000-000000000005', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
     'NOVICE_OF_THE_MONTH', 'Novice of the Month',
     'First player under 500 leaderboard points to beat the featured Beginner Demon of the Month.',
     '/files/events/badge-novice.png', '#F9133E', 'MANUAL')
ON CONFLICT DO NOTHING;

-- Preserve any existing custom icon on the active automatic badge.
UPDATE badges
SET icon_path = '/files/events/badge-hardest.png'
WHERE deleted_at IS NULL AND code = 'TOP_DEMON' AND (icon_path IS NULL OR BTRIM(icon_path) = '');

-- 3. Seed the three featured community events (matching demons by title)
INSERT INTO community_events (
    id, created_at, updated_at,
    title_bg, title_en, description_bg, description_en,
    demon_id, badge_id, banner_image, badge_image,
    started_at, ends_at, active
)
VALUES
    (
        'ec000000-0000-0000-0000-000000000001',
        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
        'Extended Demon на месеца: Lucid Nightmares',
        'Extended Demon of the Month: Lucid Nightmares',
        'Първият играч, който мине нивото през месеца, печели специалния бадж „Extended of the Month“.',
        'The first player to beat Lucid Nightmares during the month earns the special "Extended of the Month" badge.',
        (SELECT id FROM demons WHERE deleted_at IS NULL AND LOWER(level_title) = 'lucid nightmares' ORDER BY id LIMIT 1),
        (SELECT id FROM badges WHERE deleted_at IS NULL AND code = 'EXTENDED_OF_THE_MONTH' ORDER BY id LIMIT 1),
        '/files/events/event-lucid.png',
        '/files/events/badge-extended.png',
        DATE_TRUNC('month', CURRENT_TIMESTAMP),
        DATE_TRUNC('month', CURRENT_TIMESTAMP) + INTERVAL '1 month',
        TRUE
    ),
    (
        'ec000000-0000-0000-0000-000000000002',
        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
        'Beginner Demon на месеца: Cataclysm',
        'Beginner Demon of the Month: Cataclysm',
        'Първият играч, който мине нивото през месеца, печели специалния бадж „Novice of the Month“. (За да участваш трябва да си под 500 точки на ранглистата)',
        'The first player to beat Cataclysm during the month earns the special "Novice of the Month" badge. (Must be under 500 leaderboard points to participate)',
        (SELECT id FROM demons WHERE deleted_at IS NULL AND LOWER(level_title) = 'cataclysm' ORDER BY id LIMIT 1),
        (SELECT id FROM badges WHERE deleted_at IS NULL AND code = 'NOVICE_OF_THE_MONTH' ORDER BY id LIMIT 1),
        '/files/events/event-cataclysm.png',
        '/files/events/badge-novice.png',
        DATE_TRUNC('month', CURRENT_TIMESTAMP),
        DATE_TRUNC('month', CURRENT_TIMESTAMP) + INTERVAL '1 month',
        TRUE
    ),
    (
        'ec000000-0000-0000-0000-000000000003',
        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
        'Race to the Top - Кой ще детронира Subterminal Point?',
        'Race to the Top - Who will dethrone Subterminal Point?',
        'Играчът, който успее да детронира текущия #1 демон - Subterminal Point, получава баджа Hardest Level.',
        'The player who dethrones the current #1 demon - Subterminal Point - claims the Hardest Level badge.',
        (SELECT id FROM demons WHERE deleted_at IS NULL AND LOWER(level_title) = 'subterminal point' ORDER BY id LIMIT 1),
        (SELECT id FROM badges WHERE deleted_at IS NULL AND code = 'TOP_DEMON' ORDER BY id LIMIT 1),
        '/files/events/event-subterminal.png',
        '/files/events/badge-hardest.png',
        CURRENT_TIMESTAMP,
        NULL,
        TRUE
    )
ON CONFLICT (id) DO NOTHING;
