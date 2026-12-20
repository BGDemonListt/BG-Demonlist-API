-- Recalculate active demon points using the position-based piecewise formula
-- and backfill active player points, hardest demons, and leaderboard ranks.

UPDATE demons
SET points = CASE
    WHEN position <= 20 THEN 322.2::DOUBLE PRECISION * POWER(0.945::DOUBLE PRECISION, (position - 1)::DOUBLE PRECISION) + 0.8::DOUBLE PRECISION
    WHEN position <= 400 THEN 106.2::DOUBLE PRECISION * POWER(0.9882::DOUBLE PRECISION, (position - 20)::DOUBLE PRECISION)
    ELSE 1.0::DOUBLE PRECISION
END
WHERE deleted_at IS NULL
  AND position >= 1;

WITH completed AS (
    SELECT DISTINCT r.holder_id AS player_id, r.demon_id
    FROM record_submissions r
    JOIN demons d ON d.id = r.demon_id
    WHERE r.deleted_at IS NULL
      AND d.deleted_at IS NULL
      AND r.status = 'ACCEPTED'
),
player_scores AS (
    SELECT
        p.id AS player_id,
        COALESCE(SUM(d.points), 0.0::DOUBLE PRECISION) AS total_points,
        (ARRAY_AGG(d.id ORDER BY d.position ASC, d.id ASC) FILTER (WHERE d.id IS NOT NULL))[1] AS hardest_demon_id,
        MIN(d.position) AS hardest_position
    FROM players p
    LEFT JOIN completed c ON c.player_id = p.id
    LEFT JOIN demons d ON d.id = c.demon_id
    WHERE p.deleted_at IS NULL
    GROUP BY p.id
),
ranked AS (
    SELECT
        ps.player_id,
        ps.total_points,
        ps.hardest_demon_id,
        CASE
            WHEN ps.total_points > 0.0::DOUBLE PRECISION THEN
                ROW_NUMBER() OVER (
                    PARTITION BY (ps.total_points > 0.0::DOUBLE PRECISION)
                    ORDER BY ps.total_points DESC,
                             ps.hardest_position ASC,
                             LOWER(COALESCE(p.name, '')) ASC,
                             p.id ASC
                )
            ELSE NULL
        END AS new_rank
    FROM player_scores ps
    JOIN players p ON p.id = ps.player_id
)
UPDATE players p
SET points = r.total_points,
    hardest_demon_id = r.hardest_demon_id,
    rank = r.new_rank
FROM ranked r
WHERE p.id = r.player_id;
