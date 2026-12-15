package com.exammate.backend.service;

import com.exammate.backend.entity.RevokedToken;
import com.exammate.backend.repository.RevokedTokenRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
public class TokenBlacklistService {

    private final RevokedTokenRepository revokedTokenRepository;
    private final Clock clock;

    @Autowired
    public TokenBlacklistService(RevokedTokenRepository revokedTokenRepository) {
        this(revokedTokenRepository, Clock.systemUTC());
    }

    public TokenBlacklistService(RevokedTokenRepository revokedTokenRepository, Clock clock) {
        this.revokedTokenRepository = revokedTokenRepository;
        this.clock = clock;
    }

    public void revoke(String token, Instant expiresAt) {
        if (token == null || token.isBlank() || expiresAt == null) {
            return;
        }
        Instant now = clock.instant();
        if (!expiresAt.isAfter(now)) {
            return;
        }

        String tokenHash = TokenHashSupport.sha256Hex(token);
        if (revokedTokenRepository.existsById(tokenHash)) {
            return;
        }

        try {
            revokedTokenRepository.save(new RevokedToken(tokenHash, expiresAt, now));
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent logout of the same JWT is idempotent.
        }
    }

    @Transactional(readOnly = true)
    public boolean isRevoked(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        String tokenHash = TokenHashSupport.sha256Hex(token);
        return revokedTokenRepository.existsByTokenHashAndExpiresAtAfter(tokenHash, clock.instant());
    }

    @Scheduled(fixedDelayString = "${app.auth.cleanup-interval-ms:300000}")
    @Transactional
    public int cleanupExpired() {
        return revokedTokenRepository.deleteExpiredBefore(clock.instant());
    }
}
