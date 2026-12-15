package com.exammate.backend.service;

import com.exammate.backend.dto.AIModelDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class AIModelRegistry {

    private record ModelTemplate(
            String provider,
            String providerDisplayName,
            String modelId,
            String displayName,
            String description,
            String tier,
            List<String> capabilities,
            boolean defaultForProvider
    ) {
    }

    private static final List<ModelTemplate> REGISTERED_MODELS = List.of(
            // Google Gemini
            new ModelTemplate(
                    "gemini", "Google Gemini", "gemini-3.8-flash",
                    "Gemini 3.8 Flash",
                    "Fast, high-intelligence Flash model with adaptive reasoning and 1M context.",
                    "Fast / Reasoning",
                    List.of("exam-answers", "diagrams", "tables", "code", "structured-notes"),
                    true
            ),
            new ModelTemplate(
                    "gemini", "Google Gemini", "gemini-4-hydrogen",
                    "Gemini 4 Hydrogen",
                    "Optimized for fast, dependable coding, structured synthesis, and technical questions.",
                    "Standard",
                    List.of("exam-answers", "code", "technical-writing", "tables"),
                    false
            ),
            new ModelTemplate(
                    "gemini", "Google Gemini", "gemini-4-neon",
                    "Gemini 4 Neon",
                    "Frontier intelligence for balanced end-to-end multi-part exam answers.",
                    "Frontier",
                    List.of("exam-answers", "deep-reasoning", "tables", "diagrams"),
                    false
            ),
            new ModelTemplate(
                    "gemini", "Google Gemini", "gemini-4-carbon",
                    "Gemini 4 Carbon",
                    "Deepest Gemini reasoning tier for complex analytical and 13-16 mark essays.",
                    "Frontier Reasoning",
                    List.of("exam-answers", "deep-reasoning", "algorithms", "comparisons"),
                    false
            ),

            // Anthropic Claude
            new ModelTemplate(
                    "anthropic", "Anthropic Claude", "claude-sonnet-5-5",
                    "Claude Sonnet 5.5",
                    "Balanced speed and strong structured academic writing.",
                    "Balanced",
                    List.of("exam-answers", "structured-notes", "code", "tables"),
                    true
            ),
            new ModelTemplate(
                    "anthropic", "Anthropic Claude", "claude-opus-5-5",
                    "Claude Opus 5.5",
                    "Flagship Claude model for deep synthesis and comprehensive long-form answers.",
                    "Flagship",
                    List.of("exam-answers", "deep-reasoning", "essays", "code"),
                    false
            ),
            new ModelTemplate(
                    "anthropic", "Anthropic Claude", "claude-haiku-5-5",
                    "Claude Haiku 5.5",
                    "Low-latency lightweight Claude model ideal for concise 2-5 mark answers.",
                    "Fast / Lightweight",
                    List.of("exam-answers", "short-answers", "summaries"),
                    false
            ),

            // Moonshot AI Kimi
            new ModelTemplate(
                    "kimi", "Moonshot AI (Kimi)", "kimi-k3.1-pro",
                    "Kimi K3.1 Pro",
                    "Flagship Moonshot AI model for 1M-context reasoning and detailed explanations.",
                    "Flagship",
                    List.of("exam-answers", "deep-reasoning", "tables", "long-context"),
                    true
            ),
            new ModelTemplate(
                    "kimi", "Moonshot AI (Kimi)", "kimi-k3.1-pro-highspeed",
                    "Kimi K3.1 Pro Highspeed",
                    "High-speed variant of Kimi K3.1 Pro for low-latency coding and exam answers.",
                    "High Speed",
                    List.of("exam-answers", "code", "structured-notes", "long-context"),
                    false
            ),

            // Groq
            new ModelTemplate(
                    "groq", "Groq", "openai/gpt-oss-120b",
                    "GPT-OSS 120B (Groq)",
                    "High-speed open-weight MoE flagship model for detailed reasoning (~500 tok/s).",
                    "High Speed",
                    List.of("exam-answers", "reasoning", "code", "tables"),
                    true
            ),
            new ModelTemplate(
                    "groq", "Groq", "openai/gpt-oss-20b",
                    "GPT-OSS 20B (Groq)",
                    "Ultra-fast lightweight MoE model (~1000 tok/s) for quick revisions.",
                    "Ultra Fast",
                    List.of("exam-answers", "short-answers", "fast-drafts"),
                    false
            ),
            new ModelTemplate(
                    "groq", "Groq", "qwen/qwen3.8-27b",
                    "Qwen 3.8 27B (Groq)",
                    "Strong coding and thinking model hosted on Groq LPU inference.",
                    "Reasoning / Code",
                    List.of("exam-answers", "code", "reasoning", "tables"),
                    false
            ),

            // Tencent Hunyuan
            new ModelTemplate(
                    "hunyuan", "Tencent Hunyuan", "hunyuan-turbos-latest",
                    "Hunyuan TurboS",
                    "Low-latency Mixture-of-Experts model with adaptive reasoning.",
                    "Standard",
                    List.of("exam-answers", "reasoning", "structured-notes"),
                    true
            ),
            new ModelTemplate(
                    "hunyuan", "Tencent Hunyuan", "hunyuan-lite",
                    "Hunyuan Lite",
                    "Lightweight dense model for fast, concise examination responses.",
                    "Lightweight",
                    List.of("exam-answers", "short-answers"),
                    false
            )
    );

    private final AIProviderFactory providerFactory;

    public AIModelRegistry(AIProviderFactory providerFactory) {
        this.providerFactory = providerFactory;
    }

    public List<AIModelDescriptor> listAllModels() {
        return REGISTERED_MODELS.stream()
                .map(template -> {
                    boolean available = providerFactory.findProvider(template.provider())
                            .map(AIProvider::isConfigured)
                            .orElse(false);
                    return new AIModelDescriptor(
                            template.provider(),
                            template.providerDisplayName(),
                            template.modelId(),
                            template.displayName(),
                            template.description(),
                            template.tier(),
                            template.capabilities(),
                            available,
                            template.defaultForProvider()
                    );
                })
                .toList();
    }

    public Optional<AIModelDescriptor> findModel(String providerId, String modelId) {
        if (modelId == null || modelId.isBlank()) {
            return Optional.empty();
        }
        String normalizedProvider = providerFactory.normalizeProviderName(providerId);
        String targetModel = modelId.trim().toLowerCase(Locale.ROOT);
        return listAllModels().stream()
                .filter(m -> m.getProvider().equals(normalizedProvider)
                        && m.getModelId().toLowerCase(Locale.ROOT).equals(targetModel))
                .findFirst();
    }

    public String resolveModelForProvider(AIProvider provider, String requestedModelId) {
        if (requestedModelId == null || requestedModelId.isBlank()) {
            String providerDefault = provider.getDefaultModel();
            if (providerDefault != null && !providerDefault.isBlank()) {
                return providerDefault.trim();
            }
            return REGISTERED_MODELS.stream()
                    .filter(m -> m.provider().equals(provider.getProviderName()) && m.defaultForProvider())
                    .map(ModelTemplate::modelId)
                    .findFirst()
                    .orElse(null);
        }
        String trimmed = requestedModelId.trim();
        return findModel(provider.getProviderName(), trimmed)
                .map(AIModelDescriptor::getModelId)
                .orElse(trimmed);
    }
}
