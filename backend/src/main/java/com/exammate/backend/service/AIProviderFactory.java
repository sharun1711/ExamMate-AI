package com.exammate.backend.service;

import com.exammate.backend.dto.ProviderHealthStatus;
import com.exammate.backend.exception.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
public class AIProviderFactory {

    private static final List<String> FALLBACK_ORDER = List.of(
            "gemini",
            "groq",
            "anthropic",
            "kimi",
            "hunyuan"
    );

    private final Map<String, AIProvider> providersByName = new LinkedHashMap<>();

    @Autowired
    public AIProviderFactory(List<AIProvider> providers) {
        for (AIProvider provider : providers) {
            String key = resolveProviderKey(provider);
            if (key != null && !key.isBlank()) {
                providersByName.put(key.toLowerCase(Locale.ROOT), provider);
            }
        }
    }

    private String resolveProviderKey(AIProvider provider) {
        String name = provider.getProviderName();
        if (name != null && !name.isBlank()) {
            return name;
        }
        String className = provider.getClass().getSimpleName().toLowerCase(Locale.ROOT);
        if (className.contains("gemini")) return "gemini";
        if (className.contains("groq")) return "groq";
        if (className.contains("anthropic")) return "anthropic";
        if (className.contains("kimi")) return "kimi";
        if (className.contains("hunyuan")) return "hunyuan";
        return null;
    }

    public AIProviderFactory(GeminiService geminiService, GroqService groqService) {
        this(List.of(geminiService, groqService));
    }

    public String normalizeProviderName(String providerName) {
        if (providerName == null || providerName.isBlank()) {
            return "gemini";
        }
        String lower = providerName.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "claude" -> "anthropic";
            case "moonshot" -> "kimi";
            case "tencent" -> "hunyuan";
            default -> lower;
        };
    }

    public Optional<AIProvider> findProvider(String providerName) {
        return Optional.ofNullable(providersByName.get(normalizeProviderName(providerName)));
    }

    public AIProvider getProvider(String providerName) {
        String normalized = normalizeProviderName(providerName);
        AIProvider provider = providersByName.get(normalized);
        if (provider == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported AI provider: " + providerName);
        }
        return provider;
    }

    public Optional<AIProvider> getFallbackProvider(String primaryProviderName) {
        return getFallbackProviders(primaryProviderName).stream().findFirst();
    }

    public List<AIProvider> getFallbackProviders(String primaryProviderName) {
        String normalizedPrimary = normalizeProviderName(primaryProviderName);
        List<AIProvider> fallbacks = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        seen.add(normalizedPrimary);

        for (String candidateName : FALLBACK_ORDER) {
            AIProvider candidate = providersByName.get(candidateName);
            if (isEligibleFallback(candidate, seen)) {
                seen.add(candidate.getProviderName().toLowerCase(Locale.ROOT));
                fallbacks.add(candidate);
            }
        }
        for (AIProvider candidate : providersByName.values()) {
            if (isEligibleFallback(candidate, seen)) {
                seen.add(candidate.getProviderName().toLowerCase(Locale.ROOT));
                fallbacks.add(candidate);
            }
        }
        return List.copyOf(fallbacks);
    }

    private boolean isEligibleFallback(AIProvider candidate, Set<String> seen) {
        if (candidate == null || !candidate.isConfigured()) {
            return false;
        }
        String name = candidate.getProviderName();
        return name != null && !name.isBlank() && !seen.contains(name.toLowerCase(Locale.ROOT));
    }

    public Map<String, Boolean> getProviderAvailability() {
        Map<String, Boolean> availability = new LinkedHashMap<>();
        for (AIProvider provider : providersByName.values()) {
            availability.put(provider.getProviderName(), provider.isConfigured());
        }
        return availability;
    }

    public List<AIProvider> getAllProviders() {
        return List.copyOf(providersByName.values());
    }

    public List<ProviderHealthStatus> checkAllHealth() {
        return providersByName.values().stream()
                .map(AIProvider::checkHealth)
                .toList();
    }

    public ProviderHealthStatus checkHealth(String providerName) {
        return getProvider(providerName).checkHealth();
    }
}
