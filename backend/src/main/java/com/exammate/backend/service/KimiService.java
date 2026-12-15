package com.exammate.backend.service;

import com.exammate.backend.dto.ProviderHealthStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class KimiService implements AIProvider {

    private static final String BASE_URL = "https://api.moonshot.ai/v1";

    private final OpenAICompatibleProviderSupport support;

    public KimiService(
            @Value("${kimi.api.key:}") String apiKey,
            @Value("${kimi.model:kimi-k3.1-pro}") String model) {
        String defaultModel = (model == null || model.isBlank()) ? "kimi-k3.1-pro" : model.trim();
        this.support = new OpenAICompatibleProviderSupport("kimi", "Moonshot AI (Kimi)", BASE_URL, apiKey, defaultModel);
    }

    @Override
    public String getProviderName() {
        return "kimi";
    }

    @Override
    public String getDisplayName() {
        return "Moonshot AI (Kimi)";
    }

    @Override
    public String getDefaultModel() {
        return support.getDefaultModel();
    }

    @Override
    public boolean isConfigured() {
        return support.isConfigured();
    }

    @Override
    public String generateAnswer(String prompt, String modelId) {
        return support.generateAnswer(prompt, modelId);
    }

    @Override
    public ProviderHealthStatus checkHealth() {
        return support.checkModelsEndpointHealth();
    }
}
