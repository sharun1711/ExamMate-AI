package com.exammate.backend.security;

import com.exammate.backend.dto.LoginResponse;
import com.exammate.backend.entity.User;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.service.GoogleAccountLinkingService;
import com.exammate.backend.service.JwtService;
import com.exammate.backend.service.OAuth2CodeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Map;

@Component
public class OAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {

    private final GoogleAccountLinkingService linkingService;
    private final JwtService jwtService;
    private final OAuth2CodeService codeService;
    private final String frontendRedirectUri;

    public OAuth2LoginSuccessHandler(
            GoogleAccountLinkingService linkingService,
            JwtService jwtService,
            OAuth2CodeService codeService,
            @Value("${app.oauth2.frontend-redirect-uri:http://localhost:5173}") String frontendRedirectUri) {
        this.linkingService = linkingService;
        this.jwtService = jwtService;
        this.codeService = codeService;
        this.frontendRedirectUri = frontendRedirectUri;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException {
        try {
            OAuth2User principal = (OAuth2User) authentication.getPrincipal();
            Map<String, Object> attrs = principal.getAttributes();

            String sub = stringAttr(attrs.get("sub"));
            String email = stringAttr(attrs.get("email"));
            boolean emailVerified = isTruthy(attrs.get("email_verified"));
            String name = stringAttr(attrs.get("name"));
            String picture = stringAttr(attrs.get("picture"));

            User user = linkingService.resolveOrLinkUser(sub, email, emailVerified, name, picture);
            String token = jwtService.generateToken(user.getId(), user.getEmail());
            String code = codeService.createCode(new LoginResponse(
                    user.getId(),
                    user.getName(),
                    user.getEmail(),
                    token
            ));

            String redirectUrl = UriComponentsBuilder.fromUriString(frontendRedirectUri)
                    .queryParam("oauth_code", code)
                    .build()
                    .toUriString();
            response.sendRedirect(redirectUrl);
        } catch (ApiException ex) {
            String redirectUrl = UriComponentsBuilder.fromUriString(frontendRedirectUri)
                    .queryParam("oauth_error", ex.getMessage())
                    .build()
                    .toUriString();
            response.sendRedirect(redirectUrl);
        } catch (Exception ex) {
            String redirectUrl = UriComponentsBuilder.fromUriString(frontendRedirectUri)
                    .queryParam("oauth_error", "Google sign-in failed. Please try again.")
                    .build()
                    .toUriString();
            response.sendRedirect(redirectUrl);
        }
    }

    private String stringAttr(Object value) {
        return value == null ? null : value.toString();
    }

    private boolean isTruthy(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        return value != null && "true".equalsIgnoreCase(value.toString());
    }
}
