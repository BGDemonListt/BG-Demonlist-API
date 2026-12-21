package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.models.entity.User;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, UUID>,
        JpaSpecificationExecutor<User> {

    @Query("SELECT u.player.id FROM User u WHERE u.player.id IN :ids")
    Set<UUID> findOwnedPlayerIds(@Param("ids") Set<UUID> ids);

    @Override
    @EntityGraph(attributePaths = "player")
    Page<User> findAll(
            Specification<User> specification,
            Pageable pageable);

    Optional<User> findByEmail(String email);

    /** Looks up a user by email while excluding soft-deleted accounts. */
    Optional<User> findByEmailAndDeletedAtIsNull(String email);

    /** Serializes token issuance with deletion and restoration for an active account. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.deletedAt IS NULL AND u.email = :email")
    Optional<User> findActiveByEmailForUpdate(@Param("email") String email);

    Optional<User> findByDiscord_Id(String discordId);

    boolean existsByPlayer_Id(UUID playerId);

    /** Locks the account even when it has been deleted, so an admin can restore it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.deletedAt IS NULL AND u.id = :id")
    Optional<User> findActiveByIdForUpdate(@Param("id") UUID id);

    @Query("SELECT u.id FROM User u "
            + "WHERE u.enabled = false AND u.createdAt < :threshold AND u.deletedAt IS NULL")
    List<UUID> findUnconfirmedUserIdsCreatedBefore(@Param("threshold") LocalDateTime threshold);
}
