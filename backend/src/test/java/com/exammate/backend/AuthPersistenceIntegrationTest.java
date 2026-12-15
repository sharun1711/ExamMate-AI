package com.exammate.backend;

import com.exammate.backend.dto.LoginResponse;
import com.exammate.backend.entity.OAuth2LoginCode;
import com.exammate.backend.entity.RevokedToken;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.OAuth2LoginCodeRepository;
import com.exammate.backend.repository.RevokedTokenRepository;
import com.exammate.backend.service.OAuth2CodeService;
import com.exammate.backend.service.TokenBlacklistService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:exammate_auth_persist_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
class AuthPersistenceIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private RevokedTokenRepository revokedTokenRepository;

    @Autowired
    private OAuth2LoginCodeRepository oAuth2LoginCodeRepository;

    @Autowired
    private OAuth2CodeService oAuth2CodeService;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        revokedTokenRepository.deleteAll();
        oAuth2LoginCodeRepository.deleteAll();
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void revokedTokenPersistsAcrossServiceRecreationAndNeverStoresRawToken() {
        String rawJwt = "header.payload.signature." + System.nanoTime();
        Instant expiresAt = Instant.now().plusSeconds(3600);

        TokenBlacklistService writerService = new TokenBlacklistService(revokedTokenRepository);
        writerService.revoke(rawJwt, expiresAt);
        // Duplicate revoke is idempotent
        writerService.revoke(rawJwt, expiresAt);

        // Recreate a fresh service instance simulating an application restart
        TokenBlacklistService restartedService = new TokenBlacklistService(revokedTokenRepository);
        assertTrue(restartedService.isRevoked(rawJwt));

        List<RevokedToken> rows = revokedTokenRepository.findAll();
        assertEquals(1, rows.size());
        RevokedToken stored = rows.get(0);
        assertEquals(64, stored.getTokenHash().length());
        assertNotEquals(rawJwt, stored.getTokenHash());
        assertFalse(stored.getTokenHash().contains(rawJwt));
        assertTrue(revokedTokenRepository.findById(rawJwt).isEmpty());
    }

    @Test
    void oauthCodePersistsAcrossServiceRecreationWipesPayloadOnRedemptionAndRejectsReplay() {
        String rawJwt = "eyJhbGciOiJIUzI1NiJ9.testPayload." + System.nanoTime();
        OAuth2CodeService writerService = new OAuth2CodeService(oAuth2LoginCodeRepository, jwtSecret, Clock.systemUTC());

        String rawCode = writerService.createCode(new LoginResponse(42L, "OAuth Student", "oauth@example.com", rawJwt));

        List<OAuth2LoginCode> rowsBefore = oAuth2LoginCodeRepository.findAll();
        assertEquals(1, rowsBefore.size());
        OAuth2LoginCode stored = rowsBefore.get(0);
        assertEquals(64, stored.getCodeHash().length());
        assertNotEquals(rawCode, stored.getCodeHash());
        assertFalse(stored.getEncryptedToken().contains(rawJwt));
        assertFalse(stored.isConsumed());
        assertTrue(oAuth2LoginCodeRepository.findByCodeHash(rawCode).isEmpty());

        // Recreate a fresh service instance simulating an application restart
        OAuth2CodeService restartedService = new OAuth2CodeService(oAuth2LoginCodeRepository, jwtSecret, Clock.systemUTC());
        LoginResponse exchanged = restartedService.exchangeCode(rawCode);
        assertEquals(42L, exchanged.getUserId());
        assertEquals("OAuth Student", exchanged.getName());
        assertEquals("oauth@example.com", exchanged.getEmail());
        assertEquals(rawJwt, exchanged.getToken());

        // After redemption, row is marked consumed and encrypted payload is wiped
        OAuth2LoginCode afterRedeem = oAuth2LoginCodeRepository.findByCodeHash(stored.getCodeHash()).orElseThrow();
        assertTrue(afterRedeem.isConsumed());
        assertEquals("", afterRedeem.getEncryptedToken());

        // Replay is rejected with 401
        ApiException replay = assertThrows(ApiException.class, () -> restartedService.exchangeCode(rawCode));
        assertEquals(HttpStatus.UNAUTHORIZED, replay.getStatus());
    }

    @Test
    void expiredRevokedTokensAndExpiredOAuthCodesAreRejectedAndCleanedUp() {
        MutableClock clock = new MutableClock(1_700_000_000_000L);
        TokenBlacklistService blacklistService = new TokenBlacklistService(revokedTokenRepository, clock);
        OAuth2CodeService codeService = new OAuth2CodeService(oAuth2LoginCodeRepository, jwtSecret, clock);

        String jwt = "jwt.expiring." + System.nanoTime();
        blacklistService.revoke(jwt, clock.instant().plusSeconds(30));
        assertTrue(blacklistService.isRevoked(jwt));

        String code = codeService.createCode(new LoginResponse(7L, "Expiring User", "exp@example.com", "secret-jwt"));

        // Advance past both 30s token expiry and 120s OAuth code TTL
        clock.advanceMillis(121_000L);

        assertFalse(blacklistService.isRevoked(jwt));
        ApiException expiredEx = assertThrows(ApiException.class, () -> codeService.exchangeCode(code));
        assertEquals(HttpStatus.UNAUTHORIZED, expiredEx.getStatus());

        assertEquals(1, blacklistService.cleanupExpired());
        assertEquals(1, codeService.cleanupExpired());
        assertEquals(0, revokedTokenRepository.count());
        assertEquals(0, oAuth2LoginCodeRepository.count());
    }

    @Test
    void concurrentOAuthCodeRedemptionAllowsExactlyOneWinner() throws Exception {
        String rawCode = oAuth2CodeService.createCode(
                new LoginResponse(99L, "Concurrent User", "race@example.com", "race-jwt-token"));

        int threads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Boolean>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                try {
                    LoginResponse res = oAuth2CodeService.exchangeCode(rawCode);
                    return "race-jwt-token".equals(res.getToken());
                } catch (ApiException ex) {
                    assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
                    return false;
                }
            });
        }

        List<Future<Boolean>> futures = new ArrayList<>();
        for (Callable<Boolean> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.await();
        start.countDown();

        int winners = 0;
        for (Future<Boolean> future : futures) {
            if (future.get()) {
                winners++;
            }
        }
        pool.shutdown();

        assertEquals(1, winners);
    }

    @Test
    void logoutPersistsRevocationInDatabaseAndBlocksSubsequentRequests() throws Exception {
        String email = "logout.persist." + System.nanoTime() + "@example.com";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Logout Tester","email":"%s","password":"password123"}
                                """.formatted(email)))
                .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();

        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        assertEquals(1, revokedTokenRepository.count());

        // Revoked token is rejected on both protected endpoints and repeat logout calls
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;

        MutableClock(long initialMillis) {
            this.millis = new AtomicLong(initialMillis);
        }

        void advanceMillis(long delta) {
            millis.addAndGet(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }
    }
}
