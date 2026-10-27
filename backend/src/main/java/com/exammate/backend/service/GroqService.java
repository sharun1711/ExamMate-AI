package com.exammate.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class GroqService implements AIProvider {

    private static final String API_URL =
            "https://api.groq.com/openai/v1/chat/completions";

    private static final String MODEL =
        "openai/gpt-oss-120b";

    private final RestClient restClient;

    public GroqService(
            @Value("${groq.api.key}") String apiKey) {

        this.restClient = RestClient.builder()
                .baseUrl(API_URL)
                .defaultHeader(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + apiKey
                )
                .defaultHeader(
                        HttpHeaders.CONTENT_TYPE,
                        MediaType.APPLICATION_JSON_VALUE
                )
                .build();
    }

    @Override
    public String generateAnswer(String prompt) {

        Map<String, Object> requestBody = Map.of(
                "model", MODEL,
                "messages", new Object[]{
                        Map.of(
                                "role", "user",
                                "content", prompt
                        )
                }
        );

        Map response = restClient.post()
                .body(requestBody)
                .retrieve()
                .body(Map.class);

        return extractAnswer(response);
    }

    private String extractAnswer(Map response) {

        var choices = (java.util.List<Map>) response.get("choices");

        if (choices == null || choices.isEmpty()) {
            throw new RuntimeException(
                    "Groq returned an empty response."
            );
        }

        Map firstChoice = choices.get(0);
        Map message = (Map) firstChoice.get("message");

        if (message == null || message.get("content") == null) {
            throw new RuntimeException(
                    "Groq response did not contain an answer."
            );
        }

        return message.get("content").toString();
    }
}