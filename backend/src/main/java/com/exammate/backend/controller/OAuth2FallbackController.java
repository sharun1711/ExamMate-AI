package com.exammate.backend.controller;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;

@RestController
@ConditionalOnMissingBean(ClientRegistrationRepository.class)
public class OAuth2FallbackController {

    private final String frontendRedirectUri;

    public OAuth2FallbackController(
            @Value("${app.oauth2.frontend-redirect-uri:http://localhost:5173}") String frontendRedirectUri) {
        this.frontendRedirectUri = frontendRedirectUri;
    }

    @GetMapping("/oauth2/authorization/google")
    public void googleNotConfigured(HttpServletResponse response) throws IOException {
        String redirectUrl = UriComponentsBuilder.fromUriString(frontendRedirectUri)
                .queryParam("oauth_error", "Google Sign-In is not configured on the server (GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET missing).")
                .build()
                .toUriString();
        response.sendRedirect(redirectUrl);
    }
}
