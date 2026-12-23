package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.enums.MapPackTierDirection;
import com.bgdl.bgdl.models.request.MapPackTierRequest;
import com.bgdl.bgdl.models.response.MapPackTierResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MapPackTierRepository {
    private static final String SEARCH = "POSITION(LOWER(:name) IN LOWER(t.name)) > 0";
    private final NamedParameterJdbcTemplate jdbc;

    public Page<MapPackTierResponse> findPage(String name, Pageable page) {
        var params = Map.of("name", name, "size", page.getPageSize(), "offset", page.getOffset());
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM map_pack_tiers t WHERE " + SEARCH, params, Long.class);
        if (total <= page.getOffset()) {
            return new PageImpl<>(List.of(), page, total);
        }
        var entries = jdbc.query("""
                SELECT t.*, (SELECT COUNT(*) FROM map_packs p WHERE p.tier_id = t.id) AS pack_count
                FROM (SELECT id, name, color, position FROM map_pack_tiers t WHERE %s
                      ORDER BY position LIMIT :size OFFSET :offset) t
                ORDER BY t.position
                """.formatted(SEARCH), params, (row, index) ->
                new MapPackTierResponse(summary(row), row.getLong("pack_count")));
        return new PageImpl<>(entries, page, total);
    }

    public Optional<MapPackTierResponse.Summary> find(UUID id) {
        return jdbc.query("SELECT id, name, color, position FROM map_pack_tiers WHERE id = :id",
                Map.of("id", id), (row, index) -> summary(row)).stream().findFirst();
    }

    public boolean nameExists(String name, UUID id) {
        return jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM map_pack_tiers WHERE LOWER(name) = LOWER(:name) AND id <> :id)
                """, Map.of("name", name, "id", id), Boolean.class);
    }

    public void insert(UUID id, MapPackTierRequest request) {
        jdbc.update("""
                INSERT INTO map_pack_tiers (id, name, color, position)
                SELECT :id, :name, :color, COALESCE(MAX(position), 0) + 1 FROM map_pack_tiers
                """, fields(id, request));
    }

    public void update(UUID id, MapPackTierRequest request) {
        jdbc.update("UPDATE map_pack_tiers SET name = :name, color = :color WHERE id = :id", fields(id, request));
    }

    public void move(MapPackTierResponse.Summary tier, MapPackTierDirection direction) {
        String adjacent = direction == MapPackTierDirection.UP
                ? "position < :position ORDER BY position DESC"
                : "position > :position ORDER BY position ASC";
        jdbc.update("""
                WITH neighbor AS (
                    SELECT id, position FROM map_pack_tiers WHERE %s LIMIT 1
                )
                UPDATE map_pack_tiers t
                SET position = CASE WHEN t.id = :id THEN neighbor.position ELSE :position END
                FROM neighbor WHERE t.id IN (:id, neighbor.id)
                """.formatted(adjacent), Map.of("id", tier.id(), "position", tier.position()));
    }

    public boolean hasPacks(UUID id) {
        return jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM map_packs WHERE tier_id = :id)",
                Map.of("id", id), Boolean.class);
    }

    public void reassignPacks(UUID from, UUID to) {
        jdbc.update("UPDATE map_packs SET tier_id = :to WHERE tier_id = :from", Map.of("from", from, "to", to));
    }

    public void delete(UUID id) {
        jdbc.update("DELETE FROM map_pack_tiers WHERE id = :id", Map.of("id", id));
    }

    private MapPackTierResponse.Summary summary(ResultSet row) throws SQLException {
        return new MapPackTierResponse.Summary(row.getObject("id", UUID.class), row.getString("name"),
                row.getString("color"), row.getInt("position"));
    }

    private Map<String, ?> fields(UUID id, MapPackTierRequest request) {
        return Map.of("id", id, "name", request.name().strip(), "color", request.color());
    }
}
