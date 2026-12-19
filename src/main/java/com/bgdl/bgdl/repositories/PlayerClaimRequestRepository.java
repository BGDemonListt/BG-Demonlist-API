package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.enums.PlayerClaimStatus;
import com.bgdl.bgdl.models.entity.PlayerClaimRequest;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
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

public interface PlayerClaimRequestRepository extends JpaRepository<PlayerClaimRequest, UUID>,
        JpaSpecificationExecutor<PlayerClaimRequest> {
    @Override
    @EntityGraph(attributePaths = {"player", "requester", "reviewedBy"})
    Page<PlayerClaimRequest> findAll(
            Specification<PlayerClaimRequest> specification,
            Pageable pageable);

    boolean existsByRequester_IdAndStatus(UUID requesterId, PlayerClaimStatus status);

    @EntityGraph(attributePaths = {"player", "requester", "reviewedBy"})
    Optional<PlayerClaimRequest> findFirstByRequester_IdAndStatusAndDeletedAtIsNullOrderByCreatedAtDescIdAsc(
            UUID requesterId, PlayerClaimStatus status);

    List<PlayerClaimRequest> findAllByOrderByCreatedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM PlayerClaimRequest c WHERE c.id = :id")
    Optional<PlayerClaimRequest> findByIdForUpdate(@Param("id") UUID id);
}
