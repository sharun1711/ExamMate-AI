package com.exammate.backend.service;

import com.exammate.backend.dto.LoginResponse;
import com.exammate.backend.entity.OAuth2LoginCode;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.OAuth2LoginCodeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class OAuth2CodeService {

    private static final long CODE_TTL_SECONDS = 120L;

    private final OAuth2LoginCodeRepository codeRepository;
    private final String serverSecret;
    private final Clock clock;

    @Autowired
    public OAuth2CodeService(
            OAuth2LoginCodeRepository codeRepository,
            @Value("${app.jwt.secret}") String serverSecret) {
        this(codeRepository, serverSecret, Clock.systemUTC());
    }

    public OAuth2CodeService(
            OAuth2LoginCodeRepository codeRepository,
            String serverSecret,
            Clock clock) {
        this.codeRepository = codeRepository;
        this.serverSecret = serverSecret;
        this.clock = clock;
    }

    @Transactional
    public String createCode(LoginResponse loginResponse) {
        if (loginResponse == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OAuth login payload is required.");
        }

        Instant now = clock.instant();
        String rawCode = UUID.randomUUID().toString();
        String codeHash = TokenHashSupport.sha256Hex(rawCode);
        String encryptedToken = TokenHashSupport.encryptWithCode(loginResponse.getToken(), rawCode, serverSecret);

        OAuth2LoginCode entity = new OAuth2LoginCode(
                codeHash,
                loginResponse.getUserId(),
                loginResponse.getName(),
                loginResponse.getEmail(),
                encryptedToken,
                now.plusSeconds(CODE_TTL_SECONDS),
                now
        );
        codeRepository.save(entity);
        return rawCode;
    }

    @Transactional
    public LoginResponse exchangeCode(String code) {
        if (code == null || code.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OAuth authorization code is required.");
        }

        String rawCode = code.trim();
        String codeHash = TokenHashSupport.sha256Hex(rawCode);
        Instant now = clock.instant();

        OAuth2LoginCode entry = codeRepository.findByCodeHash(codeHash)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED,
                        "OAuth sign-in session expired or is invalid. Please try again."
                ));

        if (entry.isConsumed() || !entry.getExpiresAt().isAfter(now)) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "OAuth sign-in session expired or is invalid. Please try again."
            );
        }

        // Atomic database claim guarantees at most one concurrent caller can redeem this code.
        int updated = codeRepository.markConsumedIfValid(codeHash, now);
        if (updated != 1) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "OAuth sign-in session expired or is invalid. Please try again."
            );
        }

        String token = TokenHashSupport.decryptWithCode(entry.getEncryptedToken(), rawCode, serverSecret);
        return new LoginResponse(
                entry.getUserId(),
                entry.getUserName(),
                entry.getUserEmail(),
                token
        );
    }

    @Scheduled(fixedDelayString = "${app.auth.cleanup-interval-ms:300000}")
    @Transactional
    public int cleanupExpired() {
        return codeRepository.deleteExpiredOrConsumedBefore(clock.instant());
    }
}
