package com.exammate.backend.service;

import com.exammate.backend.dto.ProviderHealthStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class HunyuanService implements AIProvider {

    private static final String BASE_URL = "https://api.hunyuan.cloud.tencent.com/v1";

    private final OpenAICompatibleProviderSupport support;

    public HunyuanService(
            @Value("${hunyuan.api.key:}") String apiKey,
            @Value("${hunyuan.model:hunyuan-turbos-latest}") String model) {
        String defaultModel = (model == null || model.isBlank()) ? "hunyuan-turbos-latest" : model.trim();
        this.support = new OpenAICompatibleProviderSupport("hunyuan", "Tencent Hunyuan", BASE_URL, apiKey, defaultModel);
    }

    @Override
    public String getProviderName() {
        return "hunyuan";
    }

    @Override
    public String getDisplayName() {
        return "Tencent Hunyuan";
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
