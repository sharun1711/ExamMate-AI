package com.exammate.backend.repository;

import com.exammate.backend.entity.OAuth2LoginCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface OAuth2LoginCodeRepository extends JpaRepository<OAuth2LoginCode, String> {

    Optional<OAuth2LoginCode> findByCodeHash(String codeHash);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Transactional
    @Query("""
            UPDATE OAuth2LoginCode c
            SET c.consumed = true, c.encryptedToken = ''
            WHERE c.codeHash = :codeHash
              AND c.consumed = false
              AND c.expiresAt > :now
            """)
    int markConsumedIfValid(@Param("codeHash") String codeHash, @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query("DELETE FROM OAuth2LoginCode c WHERE c.expiresAt < :cutoff OR c.consumed = true")
    int deleteExpiredOrConsumedBefore(@Param("cutoff") Instant cutoff);
}
