package com.exammate.backend.service;

import com.exammate.backend.dto.ProviderHealthStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GroqService implements AIProvider {

    private static final String BASE_URL = "https://api.groq.com/openai/v1";

    private final OpenAICompatibleProviderSupport support;

    public GroqService(
            @Value("${groq.api.key:}") String apiKey,
            @Value("${groq.model:openai/gpt-oss-120b}") String model) {
        String defaultModel = (model == null || model.isBlank()) ? "openai/gpt-oss-120b" : model.trim();
        this.support = new OpenAICompatibleProviderSupport("groq", "Groq", BASE_URL, apiKey, defaultModel);
    }

    @Override
    public String getProviderName() {
        return "groq";
    }

    @Override
    public String getDisplayName() {
        return "Groq";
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
