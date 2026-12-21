package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.dto.LeaderboardCompletion;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.entity.RecordSubmission;
import com.bgdl.bgdl.models.response.RecordOrderResponse;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RecordSubmissionRepository extends JpaRepository<RecordSubmission, UUID>,
        JpaSpecificationExecutor<RecordSubmission> {
    String APPROVED = "r.deletedAt IS NULL AND r.status = 'ACCEPTED'";
    String ACTIVE = APPROVED + " AND r.holder.deletedAt IS NULL AND r.demon.deletedAt IS NULL";
    String FOR_LEVEL = " FROM RecordSubmission r WHERE r.demon.id = :demonId AND ";
    String DISPLAY_ORDER = " ORDER BY r.displayPosition ASC NULLS FIRST, r.createdAt ASC, r.id ASC";

    @Query("""
            SELECT r.holder.id AS playerId,
                   COUNT(DISTINCT CASE WHEN r.demon.position <= 50 THEN r.demon.id ELSE NULL END) AS mainCompletions,
                   MAX(CASE WHEN r.demon.position = 1 THEN 1 ELSE 0 END) AS topDemon
            FROM RecordSubmission r WHERE r.holder.id IN :ids
              AND r.deletedAt IS NULL AND r.holder.deletedAt IS NULL AND r.demon.deletedAt IS NULL
              AND r.status = 'ACCEPTED' AND r.progress = 100
            GROUP BY r.holder.id
            """)
    List<BadgeEligibility> findBadgeEligibility(@Param("ids") Set<UUID> ids);

    interface BadgeEligibility {
        UUID getPlayerId();
        long getMainCompletions();
        int getTopDemon();
    }

    @Query("""
            SELECT COUNT(r) FROM RecordSubmission r WHERE r.deletedAt IS NULL
              AND r.holder.deletedAt IS NULL AND r.demon.deletedAt IS NULL AND r.status = 'ACCEPTED'
            """)
    long countPublicAccepted();

    @Override
    @EntityGraph(attributePaths = {"holder", "demon"})
    Page<RecordSubmission> findAll(Specification<RecordSubmission> specification, Pageable pageable);

    @Query("""
            SELECT COUNT(DISTINCT r.holder.id) FROM RecordSubmission r
            WHERE r.demon.id = :demonId AND r.deletedAt IS NULL AND r.holder.deletedAt IS NULL
              AND r.demon.deletedAt IS NULL AND r.status = 'ACCEPTED' AND r.progress = 100
            """)
    long countVictors(@Param("demonId") UUID demonId);

    @EntityGraph(attributePaths = {"holder", "demon"})
    @Query("SELECT r" + FOR_LEVEL + ACTIVE + DISPLAY_ORDER)
    Page<RecordSubmission> findPublicRecords(@Param("demonId") UUID demonId, Pageable pageable);

    @EntityGraph(attributePaths = "holder")
    @Query("SELECT r" + FOR_LEVEL + "r.progress = 100 AND " + ACTIVE + DISPLAY_ORDER + " LIMIT 1")
    Optional<RecordSubmission> findFirstVictor(@Param("demonId") UUID demonId);

    @Query("SELECT new com.bgdl.bgdl.models.response.RecordOrderResponse$Entry"
            + "(r.id, r.holder.name, r.progress)" + FOR_LEVEL + APPROVED + DISPLAY_ORDER)
    Page<RecordOrderResponse.Entry> findOrderEntries(
            @Param("demonId") UUID demonId, Pageable pageable);

    @Query("""
            SELECT COUNT(c) FROM RecordSubmission c
            WHERE c.holder.id = :holderId AND c.deletedAt IS NULL AND c.holder.deletedAt IS NULL
              AND c.demon.deletedAt IS NULL AND c.status = 'ACCEPTED' AND c.progress = 100
              AND c.id = (SELECT r.id FROM RecordSubmission r WHERE r.demon = c.demon AND r.progress = 100 AND
            """ + ACTIVE + DISPLAY_ORDER + " LIMIT 1)")
    long countFirstVictors(@Param("holderId") UUID holderId);

    @Query("SELECT r.holder.id FROM RecordSubmission r WHERE r.id = :id")
    Optional<UUID> findHolderId(@Param("id") UUID id);

    Optional<RecordSubmission> findByDeletedAtIsNullAndId(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RecordSubmission r WHERE r.id = :id")
    Optional<RecordSubmission> findByIdForUpdate(@Param("id") UUID id);
    Optional<RecordSubmission> findByDeletedAtIsNullAndHolderIdAndDemonId(UUID holderId, UUID demonId);
    long countByDeletedAtIsNullAndHolder_Id(UUID holderId);
    List<RecordSubmission> findAllByDeletedAtIsNull();
    @EntityGraph(attributePaths = {"holder", "demon"})
    List<RecordSubmission> findAllByDeletedAtIsNullAndStatus(RecordSubmissionStatus status);
    List<RecordSubmission> findAllByDeletedAtIsNullAndStatusAndHolder(RecordSubmissionStatus status, Player holder);
    List<RecordSubmission> findAllByDeletedAtIsNullAndStatusAndDemon(RecordSubmissionStatus status, Demon demon);

    @Query("""
            SELECT DISTINCT r.holder.id FROM RecordSubmission r
            WHERE r.deletedAt IS NULL AND r.status = :status AND r.demon.id IN :demonIds
            """)
    Set<UUID> findDistinctHolderIdsByStatusAndDemonIds(
            @Param("status") RecordSubmissionStatus status,
            @Param("demonIds") Set<UUID> demonIds
    );

    @Query("""
            SELECT new com.bgdl.bgdl.models.dto.LeaderboardCompletion(r.holder.id, d, r.progress)
            FROM RecordSubmission r JOIN r.demon d
            WHERE r.deletedAt IS NULL AND r.status = 'ACCEPTED' AND r.holder.id IN :holderIds
              AND d.deletedAt IS NULL
            """)
    @QueryHints(@QueryHint(name = HibernateHints.HINT_FETCH_SIZE, value = "256"))
    Stream<LeaderboardCompletion> streamLeaderboardCompletions(@Param("holderIds") Set<UUID> holderIds);
}
