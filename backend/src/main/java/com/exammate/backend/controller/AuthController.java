package com.exammate.backend.controller;

import com.exammate.backend.dto.LoginRequest;
import com.exammate.backend.dto.LoginResponse;
import com.exammate.backend.dto.OAuthCodeExchangeRequest;
import com.exammate.backend.dto.RegisterRequest;
import com.exammate.backend.dto.UserProfileResponse;
import com.exammate.backend.entity.User;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.UserRepository;
import com.exammate.backend.service.CurrentUserService;
import com.exammate.backend.service.JwtService;
import com.exammate.backend.service.OAuth2CodeService;
import com.exammate.backend.service.TokenBlacklistService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;
    private final CurrentUserService currentUserService;
    private final OAuth2CodeService oAuth2CodeService;
    private final boolean googleOAuthEnabled;

    public AuthController(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            TokenBlacklistService tokenBlacklistService,
            CurrentUserService currentUserService,
            OAuth2CodeService oAuth2CodeService,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationRepositoryProvider) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.currentUserService = currentUserService;
        this.oAuth2CodeService = oAuth2CodeService;
        this.googleOAuthEnabled = clientRegistrationRepositoryProvider.getIfAvailable() != null;
    }

    @GetMapping("/providers")
    public ResponseEntity<Map<String, Boolean>> getAuthProviders() {
        return ResponseEntity.ok(Map.of(
                "emailPassword", true,
                "google", googleOAuthEnabled
        ));
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> register(@Valid @RequestBody RegisterRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        String trimmedName = request.getName().trim();

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email is already registered.");
        }

        String hashedPassword = passwordEncoder.encode(request.getPassword());
        User user = new User(trimmedName, normalizedEmail, hashedPassword);
        userRepository.save(user);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("message", "Registration successful."));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password."));

        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "This account uses Google Sign-In. Please continue with Google."
            );
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        String token = jwtService.generateToken(user.getId(), user.getEmail());

        return ResponseEntity.ok(new LoginResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                token
        ));
    }

    @PostMapping("/oauth2/exchange")
    public ResponseEntity<LoginResponse> exchangeOAuthCode(@Valid @RequestBody OAuthCodeExchangeRequest request) {
        return ResponseEntity.ok(oAuth2CodeService.exchangeCode(request.getCode()));
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getProfile() {
        User user = currentUserService.getCurrentUser();
        return ResponseEntity.ok(new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getAuthProvider(),
                user.isEmailVerified(),
                user.getAvatarUrl(),
                user.getCreatedAt()
        ));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            if (!token.isEmpty()) {
                try {
                    tokenBlacklistService.revoke(token, jwtService.extractExpiration(token));
                } catch (Exception ignored) {
                    // Token already invalid/expired; client logout still succeeds.
                }
            }
        }
        return ResponseEntity.ok(Map.of("message", "Logged out successfully."));
    }
}
