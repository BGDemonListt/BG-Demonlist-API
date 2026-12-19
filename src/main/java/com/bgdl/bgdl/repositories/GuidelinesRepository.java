package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.models.entity.Guidelines;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuidelinesRepository extends JpaRepository<Guidelines, UUID> {
    Optional<Guidelines> findByIdAndDeletedAtIsNull(UUID id);
}
