package com.exammate.backend.dto;

import java.time.LocalDateTime;

public class UserProfileResponse {

    private final Long userId;
    private final String name;
    private final String email;
    private final String role;
    private final String authProvider;
    private final boolean emailVerified;
    private final String avatarUrl;
    private final LocalDateTime createdAt;

    public UserProfileResponse(
            Long userId,
            String name,
            String email,
            String role,
            String authProvider,
            boolean emailVerified,
            String avatarUrl,
            LocalDateTime createdAt) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.role = role;
        this.authProvider = authProvider;
        this.emailVerified = emailVerified;
        this.avatarUrl = avatarUrl;
        this.createdAt = createdAt;
    }

    public Long getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public String getAuthProvider() {
        return authProvider;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
