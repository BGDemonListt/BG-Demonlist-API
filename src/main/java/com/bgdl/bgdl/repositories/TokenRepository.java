package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.models.entity.Token;
import com.bgdl.bgdl.models.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface TokenRepository extends JpaRepository<Token, Long> {
    List<Token> findAllByUser(User user);

    /** Removes every session token for the account in a single statement. */
    @Modifying
    @Transactional
    @Query("DELETE FROM Token t WHERE t.user = :user")
    void deleteAllByUser(@Param("user") User user);

    Optional<Token> findByToken(String token);
}
