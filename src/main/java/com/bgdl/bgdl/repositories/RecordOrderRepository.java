package com.bgdl.bgdl.repositories;

import java.sql.Array;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.stereotype.Repository;

/** Stores record order and serializes changes to the approved list for a level. */
@Repository
@RequiredArgsConstructor
public class RecordOrderRepository {
    private static final String ACTIVE_LEVEL = """
            SELECT id, record_order_revision FROM demons WHERE level_id = ? AND deleted_at IS NULL
            """;

    private final JdbcTemplate jdbc;

    public Optional<LevelRevision> findLevel(long levelId) {
        return queryLevel(ACTIVE_LEVEL, levelId);
    }

    public Optional<LevelRevision> lockLevel(long levelId) {
        return queryLevel(ACTIVE_LEVEL + " FOR UPDATE", levelId);
    }

    private Optional<LevelRevision> queryLevel(String sql, long levelId) {
        return DataAccessUtils.optionalResult(jdbc.query(sql,
                (rs, row) -> new LevelRevision(rs.getObject("id", UUID.class),
                        rs.getLong("record_order_revision")), levelId));
    }

    public boolean lockLevelForRecord(UUID recordId) {
        // Take the level lock before locking a record, matching the bulk update's lock order.
        return Boolean.TRUE.equals(jdbc.query("""
                SELECT id FROM demons WHERE id = (SELECT demon_id FROM record_submissions WHERE id = ?)
                FOR UPDATE
                """, ResultSet::next, recordId));
    }

    public void advanceRevision(UUID demonId) {
        jdbc.update("""
                UPDATE demons SET record_order_revision = record_order_revision + 1
                WHERE id = ?
                """, demonId);
    }

    public int nextPosition(UUID demonId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(MAX(display_position), 0) + 1 FROM record_submissions
                WHERE demon_id = ? AND status = 'ACCEPTED' AND deleted_at IS NULL
                """, Integer.class, demonId);
    }

    public boolean replace(UUID demonId, List<UUID> recordIds) {
        return Boolean.TRUE.equals(jdbc.execute("""
                WITH requested AS (
                    SELECT id, position::integer FROM unnest(?) WITH ORDINALITY AS input(id, position)
                ), eligible AS (
                    SELECT id FROM record_submissions
                    WHERE demon_id = ? AND status = 'ACCEPTED' AND deleted_at IS NULL
                ), validation AS (
                    SELECT COUNT(*) = (SELECT COUNT(*) FROM eligible)
                       AND COUNT(*) = COUNT(DISTINCT requested.id)
                       AND COUNT(*) = COUNT(eligible.id) AS valid
                    FROM requested LEFT JOIN eligible USING (id)
                ), updated AS (
                    UPDATE record_submissions r SET display_position = requested.position
                    FROM requested, validation
                    WHERE validation.valid AND r.id = requested.id
                      AND r.display_position IS DISTINCT FROM requested.position
                )
                SELECT valid FROM validation
                """, (PreparedStatementCallback<Boolean>) statement ->
                        executeReplacement(statement, demonId, recordIds)));
    }

    private boolean executeReplacement(PreparedStatement statement, UUID demonId, List<UUID> recordIds)
            throws SQLException {
        Array ids = statement.getConnection().createArrayOf("uuid", recordIds.toArray(UUID[]::new));
        try {
            statement.setArray(1, ids);
            statement.setObject(2, demonId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getBoolean(1);
            }
        } finally {
            ids.free();
        }
    }

    public record LevelRevision(UUID id, long revision) {
    }
}
