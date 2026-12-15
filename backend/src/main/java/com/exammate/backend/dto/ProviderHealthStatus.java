package com.exammate.backend.dto;

import java.time.Instant;

public class ProviderHealthStatus {

    private final String provider;
    private final String displayName;
    private final boolean configured;
    private final boolean healthy;
    private final String defaultModel;
    private final String message;
    private final Instant checkedAt;

    public ProviderHealthStatus(
            String provider,
            String displayName,
            boolean configured,
            boolean healthy,
            String defaultModel,
            String message) {
        this.provider = provider;
        this.displayName = displayName;
        this.configured = configured;
        this.healthy = healthy;
        this.defaultModel = defaultModel;
        this.message = message;
        this.checkedAt = Instant.now();
    }

    public String getProvider() {
        return provider;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isConfigured() {
        return configured;
    }

    public boolean isHealthy() {
        return healthy;
    }

    public String getDefaultModel() {
        return defaultModel;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }
}
