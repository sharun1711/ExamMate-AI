package com.exammate.backend;

import com.exammate.backend.dto.LoginResponse;
import com.exammate.backend.entity.User;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.UserRepository;
import com.exammate.backend.service.GoogleAccountLinkingService;
import com.exammate.backend.service.OAuth2CodeService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class GoogleAuthAndAccountLinkingTest {

    @Autowired
    private GoogleAccountLinkingService linkingService;

    @Autowired
    private OAuth2CodeService oAuth2CodeService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void createsNewGoogleUserAndBlocksPasswordLoginWithoutPassword() throws Exception {
        String email = "google.only." + System.nanoTime() + "@example.com";
        String sub = "google-sub-" + System.nanoTime();

        User user = linkingService.resolveOrLinkUser(sub, email, true, "Google Scholar", "https://example.com/a.png");

        assertNotNull(user.getId());
        assertNull(user.getPassword());
        assertEquals("GOOGLE", user.getAuthProvider());
        assertTrue(user.isEmailVerified());
        assertEquals(sub, user.getGoogleId());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"anypassword"}
                                """.formatted(email)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("This account uses Google Sign-In. Please continue with Google."));
    }

    @Test
    void rejectsUnverifiedGoogleEmailBeforeAccountLinking() {
        String email = "unverified." + System.nanoTime() + "@example.com";
        ApiException ex = assertThrows(
                ApiException.class,
                () -> linkingService.resolveOrLinkUser("sub-123", email, false, "No Verify", null)
        );
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertTrue(userRepository.findByEmailIgnoreCase(email).isEmpty());
    }

    @Test
    void securelyLinksVerifiedGoogleAccountToExistingLocalUserAndPreservesPasswordLogin() throws Exception {
        String email = "linked." + System.nanoTime() + "@example.com";
        String sub = "google-link-sub-" + System.nanoTime();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Local Student","email":"%s","password":"secret123"}
                                """.formatted(email)))
                .andExpect(status().isCreated());

        User linked = linkingService.resolveOrLinkUser(sub, email.toUpperCase(), true, "Local Student", null);
        assertEquals("LOCAL,GOOGLE", linked.getAuthProvider());
        assertEquals(sub, linked.getGoogleId());
        assertTrue(linked.isEmailVerified());

        // Existing password login still works
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"secret123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // Different Google sub claiming the same email is rejected with 409 Conflict
        ApiException conflict = assertThrows(
                ApiException.class,
                () -> linkingService.resolveOrLinkUser("different-sub-999", email, true, "Attacker", null)
        );
        assertEquals(HttpStatus.CONFLICT, conflict.getStatus());
    }

    @Test
    void oneTimeOAuthCodeExchangeConsumesCodeAndRejectsReuse() throws Exception {
        String code = oAuth2CodeService.createCode(new LoginResponse(1L, "Student", "s@example.com", "jwt-token"));

        mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-token"));

        // Second exchange with same one-time code must fail
        mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authProvidersAndUnconfiguredGoogleRedirectBehaveSafely() throws Exception {
        mockMvc.perform(get("/api/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailPassword").value(true))
                .andExpect(jsonPath("$.google").value(false));

        mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection());
    }
}
