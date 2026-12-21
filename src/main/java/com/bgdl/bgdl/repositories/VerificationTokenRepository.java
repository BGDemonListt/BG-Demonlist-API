package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.entity.VerificationToken;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, Long> {

    VerificationToken findByToken(String token);

    @Query("SELECT t.user.id FROM VerificationToken t WHERE t.token = :token")
    Optional<UUID> findUserIdByToken(@Param("token") String token);

    boolean existsByUserAndExpiryDateAfter(User user, Date expiryDate);

    void deleteAllByUser(User user);
}
