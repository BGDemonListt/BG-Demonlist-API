package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.models.entity.Badge;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BadgeRepository extends JpaRepository<Badge, UUID> {
    Optional<Badge> findByIdAndDeletedAtIsNull(UUID id);

    Optional<Badge> findByCodeAndDeletedAtIsNull(String code);

    List<Badge> findAllByDeletedAtIsNullOrderByCodeAsc();

    @Query("""
            SELECT p.id AS playerId, b AS badge FROM Player p JOIN p.badges b
            WHERE p.id IN :ids AND p.deletedAt IS NULL AND b.deletedAt IS NULL
            """)
    List<PlayerBadge> findAwards(@Param("ids") Set<UUID> ids);

    interface PlayerBadge {
        UUID getPlayerId();
        Badge getBadge();
    }
}
