package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.models.request.MapPackRequest;
import com.bgdl.bgdl.models.response.MapPackResponse;
import com.bgdl.bgdl.models.response.MapPackTierResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MapPackRepository {
    static final String PACK_SIZE = """
            (SELECT COUNT(*) FROM map_pack_levels members WHERE members.map_pack_id = m.map_pack_id)
            """;
    private static final String ELIGIBLE_RECORD = """
            r.deleted_at IS NULL AND r.status = 'ACCEPTED' AND r.progress = 100
            """;
    private static final String SEARCH = "POSITION(LOWER(:name) IN LOWER(p.name)) > 0";
    private static final String PACK_SUMMARY = """
            SELECT p.id, p.name, t.id AS tier_id, t.name AS tier_name, t.color AS tier_color,
                   t.position AS tier_position, COUNT(*) AS level_count, SUM(d.points) * 0.1 AS bonus_points
            FROM (%s) p
            JOIN map_pack_tiers t ON t.id = p.tier_id
            JOIN map_pack_levels m ON m.map_pack_id = p.id
            JOIN demons d ON d.id = m.demon_id
            GROUP BY p.id, p.name, t.id
            ORDER BY t.position, LOWER(p.name), p.id
            """;
    private static final String PLAYER_CLEARS = """
            SELECT DISTINCT r.demon_id FROM record_submissions r
            JOIN demons d ON d.id = r.demon_id AND d.deleted_at IS NULL
            WHERE r.holder_id = :playerId AND
            """ + ELIGIBLE_RECORD;
    private static final String STARTED_PACKS = """
            SELECT m.map_pack_id, COUNT(*) AS completed_count
            FROM (%s) c
            JOIN map_pack_levels m ON m.demon_id = c.demon_id
            GROUP BY m.map_pack_id
            """.formatted(PLAYER_CLEARS);

    private final NamedParameterJdbcTemplate jdbc;

    public Page<MapPackResponse.Summary> findPage(String name, UUID tierId, Pageable page) {
        var params = pageParameters(page).addValue("name", name).addValue("tierId", tierId);
        String filter = tierId == null ? SEARCH : SEARCH + " AND p.tier_id = :tierId";
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM map_packs p WHERE " + filter, params, Long.class);
        if (total <= page.getOffset()) {
            return new PageImpl<>(List.of(), page, total);
        }
        String selection = """
                SELECT p.id, p.name, p.tier_id FROM map_packs p JOIN map_pack_tiers t ON t.id = p.tier_id
                WHERE %s ORDER BY t.position, LOWER(p.name), p.id LIMIT :size OFFSET :offset
                """.formatted(filter);
        var content = jdbc.query(PACK_SUMMARY.formatted(selection), params, (row, index) -> summary(row));
        return new PageImpl<>(content, page, total);
    }

    public Optional<MapPackResponse.Summary> findSummary(UUID id) {
        String selection = "SELECT id, name, tier_id FROM map_packs WHERE id = :id";
        return jdbc.query(PACK_SUMMARY.formatted(selection), Map.of("id", id), (row, index) -> summary(row))
                .stream().findFirst();
    }

    public List<MapPackResponse.Level> findLevels(UUID id) {
        return jdbc.query("""
                SELECT d.id, d.level_id, d.level_title, d.position, d.points
                FROM map_pack_levels m JOIN demons d ON d.id = m.demon_id
                WHERE m.map_pack_id = :id ORDER BY m.display_order
                """, Map.of("id", id), (row, index) -> new MapPackResponse.Level(
                row.getObject("id", UUID.class), row.getLong("level_id"), row.getString("level_title"),
                row.getInt("position"), row.getDouble("points")));
    }

    public List<UUID> findLevelIds(UUID id) {
        return jdbc.queryForList("""
                SELECT demon_id FROM map_pack_levels WHERE map_pack_id = :id ORDER BY display_order
                """, Map.of("id", id), UUID.class);
    }

    public List<String> findPackNamesByDemonId(UUID demonId) {
        return jdbc.queryForList("""
                SELECT p.name FROM map_pack_levels m JOIN map_packs p ON p.id = m.map_pack_id
                WHERE m.demon_id = :id ORDER BY LOWER(p.name), p.id
                """, Map.of("id", demonId), String.class);
    }

    public int countActiveLevels(Set<UUID> ids) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM demons WHERE id IN (:ids) AND deleted_at IS NULL
                """, Map.of("ids", ids), Integer.class);
    }

    public boolean activePlayerExists(UUID id) {
        return jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM players WHERE id = :id AND deleted_at IS NULL)
                """, Map.of("id", id), Boolean.class);
    }

    public void insert(UUID id, MapPackRequest request) {
        jdbc.update("INSERT INTO map_packs (id, name, tier_id) VALUES (:id, :name, :tierId)", fields(id, request));
    }

    public boolean update(UUID id, MapPackRequest request) {
        return jdbc.update("UPDATE map_packs SET name = :name, tier_id = :tierId WHERE id = :id",
                fields(id, request)) > 0;
    }

    public void replaceLevels(UUID id, List<UUID> levelIds) {
        jdbc.update("DELETE FROM map_pack_levels WHERE map_pack_id = :id", Map.of("id", id));
        var batch = new MapSqlParameterSource[levelIds.size()];
        for (int index = 0; index < levelIds.size(); index++) {
            batch[index] = new MapSqlParameterSource("pack", id)
                    .addValue("demon", levelIds.get(index))
                    .addValue("order", index + 1);
        }
        jdbc.batchUpdate("""
                INSERT INTO map_pack_levels (map_pack_id, demon_id, display_order) VALUES (:pack, :demon, :order)
                """, batch);
    }

    public boolean delete(UUID id) {
        return jdbc.update("DELETE FROM map_packs WHERE id = :id", Map.of("id", id)) > 0;
    }

    public Page<MapPackResponse.Progress> findProgress(UUID playerId, Pageable page) {
        var params = pageParameters(page).addValue("playerId", playerId);
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + STARTED_PACKS + ") started",
                params, Long.class);
        if (total <= page.getOffset()) {
            return new PageImpl<>(List.of(), page, total);
        }
        var content = jdbc.query("""
                WITH started AS (%s), pack_stats AS (
                    SELECT p.id, p.name, p.tier_id, m.completed_count, %s AS level_count
                    FROM started m JOIN map_packs p ON p.id = m.map_pack_id
                ), pack_page AS (
                    SELECT * FROM pack_stats
                    ORDER BY (completed_count = level_count) DESC, LOWER(name), id
                    LIMIT :size OFFSET :offset
                )
                SELECT p.id, p.name, t.id AS tier_id, t.name AS tier_name, t.color AS tier_color,
                       t.position AS tier_position, p.level_count, p.completed_count, SUM(d.points) * 0.1 AS bonus_points
                FROM pack_page p
                JOIN map_pack_tiers t ON t.id = p.tier_id
                JOIN map_pack_levels m ON m.map_pack_id = p.id
                JOIN demons d ON d.id = m.demon_id
                GROUP BY p.id, p.name, t.id, p.level_count, p.completed_count
                ORDER BY (p.completed_count = p.level_count) DESC, LOWER(p.name), p.id
                """.formatted(STARTED_PACKS, PACK_SIZE), params, (row, index) -> {
            var pack = summary(row);
            int completed = row.getInt("completed_count");
            return new MapPackResponse.Progress(pack, completed, completed == pack.levelCount() ? pack.bonusPoints() : 0);
        });
        return new PageImpl<>(content, page, total);
    }

    public double previewBonus(UUID playerId, Set<UUID> added, Set<UUID> removed) {
        if (playerId == null && added.isEmpty()) {
            return 0;
        }
        var params = new MapSqlParameterSource("playerId", playerId)
                .addValue("added", added).addValue("removed", removed);
        var sources = new ArrayList<String>();
        if (playerId != null) {
            sources.add(PLAYER_CLEARS + (removed.isEmpty() ? "" : " AND r.demon_id NOT IN (:removed)"));
        }
        if (!added.isEmpty()) {
            sources.add("SELECT id AS demon_id FROM demons WHERE id IN (:added)");
        }
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(bonus_points), 0)
                FROM (
                    SELECT SUM(d.points) * 0.1 AS bonus_points
                    FROM (%s) c
                    JOIN map_pack_levels m ON m.demon_id = c.demon_id
                    JOIN demons d ON d.id = c.demon_id AND d.deleted_at IS NULL
                    GROUP BY m.map_pack_id
                    HAVING COUNT(*) = %s
                ) completed
                """.formatted(String.join(" UNION ", sources), PACK_SIZE), params, Double.class);
    }

    private MapPackResponse.Summary summary(ResultSet row) throws SQLException {
        var tier = new MapPackTierResponse.Summary(row.getObject("tier_id", UUID.class), row.getString("tier_name"),
                row.getString("tier_color"), row.getInt("tier_position"));
        return new MapPackResponse.Summary(row.getObject("id", UUID.class), row.getString("name"),
                tier, row.getInt("level_count"), row.getDouble("bonus_points"));
    }

    private MapSqlParameterSource pageParameters(Pageable page) {
        return new MapSqlParameterSource("size", page.getPageSize()).addValue("offset", page.getOffset());
    }

    private Map<String, ?> fields(UUID id, MapPackRequest request) {
        return Map.of("id", id, "name", request.name().strip(), "tierId", request.tierId());
    }
}
