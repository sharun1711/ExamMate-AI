package com.exammate.backend.controller;

import com.exammate.backend.dto.AIModelDescriptor;
import com.exammate.backend.dto.ProviderHealthStatus;
import com.exammate.backend.service.AIModelRegistry;
import com.exammate.backend.service.AIProvider;
import com.exammate.backend.service.AIProviderFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AIModelHubController {

    private final AIModelRegistry modelRegistry;
    private final AIProviderFactory providerFactory;

    public AIModelHubController(
            AIModelRegistry modelRegistry,
            AIProviderFactory providerFactory) {
        this.modelRegistry = modelRegistry;
        this.providerFactory = providerFactory;
    }

    @GetMapping("/models")
    public ResponseEntity<Map<String, Object>> getModels() {
        List<AIModelDescriptor> models = modelRegistry.listAllModels();
        List<Map<String, Object>> providers = providerFactory.getAllProviders().stream()
                .map(provider -> buildProviderSummary(provider, models))
                .toList();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("providers", providers);
        response.put("models", models);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/health")
    public ResponseEntity<List<ProviderHealthStatus>> checkProviderHealth(
            @RequestParam(required = false) String provider) {
        if (provider != null && !provider.isBlank()) {
            return ResponseEntity.ok(List.of(providerFactory.checkHealth(provider)));
        }
        return ResponseEntity.ok(providerFactory.checkAllHealth());
    }

    private Map<String, Object> buildProviderSummary(AIProvider provider, List<AIModelDescriptor> models) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("id", provider.getProviderName());
        summary.put("displayName", provider.getDisplayName());
        summary.put("configured", provider.isConfigured());
        summary.put("defaultModel", provider.getDefaultModel());
        summary.put("modelCount", models.stream()
                .filter(m -> m.getProvider().equals(provider.getProviderName()))
                .count());
        return summary;
    }
}
