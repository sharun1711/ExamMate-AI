package com.exammate.backend.service;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GeminiService implements AIProvider {

    private static final String MODEL = "gemini-3.8-flash";
    private static final int MAX_ATTEMPTS = 4;

    private final Client client;

    public GeminiService(@Value("${gemini.api.key}") String apiKey) {
        this.client = Client.builder()
                .apiKey(apiKey)
                .build();
    }

    @Override
    public String generateAnswer(String prompt) {

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {

            try {

                GenerateContentResponse response =
                        client.models.generateContent(
                                MODEL,
                                prompt,
                                null
                        );

                return response.text();

            } catch (Exception e) {

                String message = e.getMessage() == null
                        ? ""
                        : e.getMessage();

                // ==========================================
                // GEMINI QUOTA EXCEEDED - DO NOT RETRY
                // ==========================================

                boolean quotaExceeded =
                        message.contains("429")
                        || message.contains("quota")
                        || message.contains("Quota exceeded")
                        || message.contains(
                                "generate_content_free_tier_requests"
                        );

                if (quotaExceeded) {

                    throw new RuntimeException(
                            "Gemini API quota exceeded. "
                            + "Your current Gemini free-tier quota has been used. "
                            + "Please wait for the quota to reset "
                            + "or use another AI provider."
                    );
                }

                // ==========================================
                // TEMPORARY GEMINI ERROR - RETRY
                // ==========================================

                boolean temporaryError =
                        message.contains("503")
                        || message.contains("UNAVAILABLE")
                        || message.contains("temporarily")
                        || message.contains("high demand");

                if (!temporaryError) {

                    throw new RuntimeException(
                            "Gemini API error: " + message,
                            e
                    );
                }

                // ==========================================
                // MAX RETRIES
                // ==========================================

                if (attempt == MAX_ATTEMPTS) {

                    throw new RuntimeException(
                            "Gemini is temporarily experiencing "
                            + "high demand. Please try again later.",
                            e
                    );
                }

                // ==========================================
                // EXPONENTIAL BACKOFF
                // ==========================================

                long delay = (long) Math.pow(2, attempt) * 1000;

                System.out.println(
                        "Gemini temporarily unavailable. "
                        + "Retrying in "
                        + (delay / 1000)
                        + " seconds..."
                );

                try {

                    Thread.sleep(delay);

                } catch (InterruptedException interruptedException) {

                    Thread.currentThread().interrupt();

                    throw new RuntimeException(
                            "Gemini retry interrupted.",
                            interruptedException
                    );
                }
            }
        }

        throw new RuntimeException(
                "Unable to generate answer."
        );
    }
}