package com.exammate.backend.service;

import com.exammate.backend.dto.ProviderHealthStatus;
import com.exammate.backend.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Shared OpenAI-compatible HTTP client helper used by Groq, Moonshot Kimi, and Tencent Hunyuan.
 */
final class OpenAICompatibleProviderSupport {

    private static final Logger log = LoggerFactory.getLogger(OpenAICompatibleProviderSupport.class);
    private static final int MAX_TRANSIENT_ATTEMPTS = 2;

    private final String providerId;
    private final String displayName;
    private final String defaultModel;
    private final boolean configured;
    private final RestClient restClient;

    OpenAICompatibleProviderSupport(
            String providerId,
            String displayName,
            String baseUrl,
            String apiKey,
            String defaultModel) {
        this.providerId = providerId;
        this.displayName = displayName;
        this.defaultModel = defaultModel;
        this.configured = apiKey != null && !apiKey.isBlank();

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(60_000);

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

        if (this.configured) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey.trim());
        }

        this.restClient = builder.build();
    }

    boolean isConfigured() {
        return configured;
    }

    String getDefaultModel() {
        return defaultModel;
    }

    String generateAnswer(String prompt, String modelId) {
        if (!configured) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    displayName + " is not configured on this server. Please configure its API key or select another provider."
            );
        }

        String resolvedModel = (modelId == null || modelId.isBlank()) ? defaultModel : modelId.trim();
        Map<String, Object> requestBody = Map.of(
                "model", resolvedModel,
                "messages", List.of(
                        Map.of(
                                "role", "user",
                                "content", prompt
                        )
                )
        );

        for (int attempt = 1; attempt <= MAX_TRANSIENT_ATTEMPTS; attempt++) {
            try {
                Map<?, ?> response = restClient.post()
                        .uri("/chat/completions")
                        .body(requestBody)
                        .retrieve()
                        .body(Map.class);
                return extractContent(response);
            } catch (ApiException ex) {
                throw ex;
            } catch (HttpClientErrorException.TooManyRequests ex) {
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        displayName + " rate limit or quota reached. Please wait a moment or try another provider."
                );
            } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden ex) {
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        displayName + " authentication failed. Please check the server API key configuration."
                );
            } catch (HttpClientErrorException ex) {
                log.warn("{} client error {}: {}", displayName, ex.getStatusCode(),
                        ProviderErrorSanitizer.sanitize(ex.getMessage()));
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        displayName + " rejected the request for model '" + resolvedModel + "'."
                );
            } catch (HttpServerErrorException ex) {
                if (attempt == MAX_TRANSIENT_ATTEMPTS) {
                    HttpStatus status = ex.getStatusCode().value() == HttpStatus.GATEWAY_TIMEOUT.value()
                            ? HttpStatus.GATEWAY_TIMEOUT
                            : HttpStatus.SERVICE_UNAVAILABLE;
                    String msg = status == HttpStatus.GATEWAY_TIMEOUT
                            ? "Timed out waiting for " + displayName + ". Please try again."
                            : displayName + " is temporarily unavailable. Please try again shortly.";
                    throw new ApiException(status, msg);
                }
                sleepBackoff(attempt);
            } catch (ResourceAccessException ex) {
                throw new ApiException(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "Timed out connecting to " + displayName + ". Please try again."
                );
            } catch (Exception ex) {
                log.warn("{} unexpected error: {}", displayName, ex.getClass().getSimpleName());
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "Unable to get a response from " + displayName + ". Please try again."
                );
            }
        }

        throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to generate answer with " + displayName + ".");
    }

    ProviderHealthStatus checkModelsEndpointHealth() {
        if (!configured) {
            return new ProviderHealthStatus(
                    providerId,
                    displayName,
                    false,
                    false,
                    defaultModel,
                    "API key is not configured on the server."
            );
        }

        try {
            restClient.get()
                    .uri("/models")
                    .retrieve()
                    .toBodilessEntity();
            return new ProviderHealthStatus(
                    providerId,
                    displayName,
                    true,
                    true,
                    defaultModel,
                    "Connected and credentials verified."
            );
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden ex) {
            return new ProviderHealthStatus(
                    providerId,
                    displayName,
                    true,
                    false,
                    defaultModel,
                    "API key was rejected by " + displayName + "."
            );
        } catch (HttpClientErrorException.TooManyRequests ex) {
            return new ProviderHealthStatus(
                    providerId,
                    displayName,
                    true,
                    false,
                    defaultModel,
                    displayName + " rate limit or quota reached."
            );
        } catch (Exception ex) {
            return new ProviderHealthStatus(
                    providerId,
                    displayName,
                    true,
                    false,
                    defaultModel,
                    "Unable to reach " + displayName + " (" + ex.getClass().getSimpleName() + ")."
            );
        }
    }

    private String extractContent(Map<?, ?> response) {
        if (response == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, displayName + " returned an empty response.");
        }
        Object choicesObj = response.get("choices");
        if (!(choicesObj instanceof List<?> choices) || choices.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, displayName + " returned no choices.");
        }
        Object firstChoiceObj = choices.get(0);
        if (!(firstChoiceObj instanceof Map<?, ?> firstChoice)) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, displayName + " returned an invalid response structure.");
        }
        Object messageObj = firstChoice.get("message");
        if (!(messageObj instanceof Map<?, ?> message) || message.get("content") == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, displayName + " response did not contain an answer.");
        }
        String content = message.get("content").toString();
        if (content.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, displayName + " returned a blank answer.");
        }
        return content;
    }

    private void sleepBackoff(int attempt) {
        try {
            Thread.sleep(750L * attempt);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, displayName + " request was interrupted.");
        }
    }
}
