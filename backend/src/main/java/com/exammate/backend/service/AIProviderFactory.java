package com.exammate.backend.service;

import org.springframework.stereotype.Component;

@Component
public class AIProviderFactory {

    private final GeminiService geminiService;
    private final GroqService groqService;

    public AIProviderFactory(
            GeminiService geminiService,
            GroqService groqService) {

        this.geminiService = geminiService;
        this.groqService = groqService;
    }

    public AIProvider getProvider(String providerName) {

        if (providerName == null || providerName.isBlank()) {
            return geminiService;
        }

        if (providerName.equalsIgnoreCase("gemini")) {
            return geminiService;
        }

        if (providerName.equalsIgnoreCase("groq")) {
            return groqService;
        }

        throw new IllegalArgumentException(
                "Unsupported AI provider: " + providerName
        );
    }
}