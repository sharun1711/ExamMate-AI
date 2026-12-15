package com.exammate.backend.service;

import com.exammate.backend.dto.ProviderHealthStatus;

public interface AIProvider {

    String getProviderName();

    String getDisplayName();

    String getDefaultModel();

    boolean isConfigured();

    default String generateAnswer(String prompt) {
        return generateAnswer(prompt, getDefaultModel());
    }

    String generateAnswer(String prompt, String modelId);

    default ProviderHealthStatus checkHealth() {
        if (!isConfigured()) {
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    false,
                    false,
                    getDefaultModel(),
                    "API credentials are not configured on the server."
            );
        }
        return new ProviderHealthStatus(
                getProviderName(),
                getDisplayName(),
                true,
                true,
                getDefaultModel(),
                "Credentials configured."
        );
    }
}
