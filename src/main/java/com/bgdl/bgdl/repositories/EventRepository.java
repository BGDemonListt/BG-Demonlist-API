package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.models.entity.CommunityEvent;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface EventRepository extends JpaRepository<CommunityEvent, UUID>, JpaSpecificationExecutor<CommunityEvent> {
    @Override
    @EntityGraph(attributePaths = {"demon", "badge"})
    Page<CommunityEvent> findAll(
            Specification<CommunityEvent> specification,
            Pageable pageable);

    Optional<CommunityEvent> findByIdAndDeletedAtIsNull(UUID id);
}
