package com.exammate.backend.service;

import com.exammate.backend.dto.ProviderHealthStatus;
import com.exammate.backend.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class AnthropicService implements AIProvider {

    private static final Logger log = LoggerFactory.getLogger(AnthropicService.class);
    private static final String BASE_URL = "https://api.anthropic.com/v1";
    private static final String ANTHROPIC_VERSION = "2026-10-21";
    private static final int MAX_ATTEMPTS = 2;

    private final String defaultModel;
    private final boolean configured;
    private final RestClient restClient;

    public AnthropicService(
            @Value("${anthropic.api.key:}") String apiKey,
            @Value("${anthropic.model:claude-sonnet-5-5}") String model) {
        this.defaultModel = (model == null || model.isBlank()) ? "claude-sonnet-5-5" : model.trim();
        this.configured = apiKey != null && !apiKey.isBlank();

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(60_000);

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(BASE_URL)
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("anthropic-version", ANTHROPIC_VERSION);

        if (this.configured) {
            builder.defaultHeader("x-api-key", apiKey.trim());
        }

        this.restClient = builder.build();
    }

    @Override
    public String getProviderName() {
        return "anthropic";
    }

    @Override
    public String getDisplayName() {
        return "Anthropic Claude";
    }

    @Override
    public String getDefaultModel() {
        return defaultModel;
    }

    @Override
    public boolean isConfigured() {
        return configured;
    }

    @Override
    public String generateAnswer(String prompt, String modelId) {
        if (!configured) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Anthropic Claude is not configured. Please set ANTHROPIC_API_KEY or switch to another provider."
            );
        }

        String resolvedModel = (modelId == null || modelId.isBlank()) ? defaultModel : modelId.trim();
        Map<String, Object> requestBody = Map.of(
                "model", resolvedModel,
                "max_tokens", 4096,
                "messages", List.of(
                        Map.of(
                                "role", "user",
                                "content", prompt
                        )
                )
        );

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                Map<?, ?> response = restClient.post()
                        .uri("/messages")
                        .body(requestBody)
                        .retrieve()
                        .body(Map.class);
                return extractText(response);
            } catch (ApiException ex) {
                throw ex;
            } catch (HttpClientErrorException.TooManyRequests ex) {
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Anthropic Claude rate limit or quota reached. Please wait or switch providers."
                );
            } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden ex) {
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "Anthropic API authentication failed. Please check ANTHROPIC_API_KEY."
                );
            } catch (HttpClientErrorException ex) {
                log.warn("Anthropic client error {}: {}", ex.getStatusCode(),
                        ProviderErrorSanitizer.sanitize(ex.getMessage()));
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "Anthropic rejected the request for model '" + resolvedModel + "'."
                );
            } catch (HttpServerErrorException ex) {
                if (attempt == MAX_ATTEMPTS) {
                    HttpStatus status = ex.getStatusCode().value() == HttpStatus.GATEWAY_TIMEOUT.value()
                            ? HttpStatus.GATEWAY_TIMEOUT
                            : HttpStatus.SERVICE_UNAVAILABLE;
                    String msg = status == HttpStatus.GATEWAY_TIMEOUT
                            ? "Timed out waiting for Anthropic Claude. Please try again."
                            : "Anthropic Claude is temporarily unavailable. Please try again shortly.";
                    throw new ApiException(status, msg);
                }
                sleepBackoff(attempt);
            } catch (ResourceAccessException ex) {
                throw new ApiException(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "Timed out connecting to Anthropic Claude. Please try again."
                );
            } catch (Exception ex) {
                log.warn("Anthropic unexpected error: {}", ex.getClass().getSimpleName());
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "Unable to get a response from Anthropic Claude. Please try again."
                );
            }
        }

        throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to generate answer with Anthropic Claude.");
    }

    @Override
    public ProviderHealthStatus checkHealth() {
        if (!configured) {
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    false,
                    false,
                    defaultModel,
                    "ANTHROPIC_API_KEY is not configured on the server."
            );
        }

        try {
            restClient.get()
                    .uri("/models")
                    .retrieve()
                    .toBodilessEntity();
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    true,
                    true,
                    defaultModel,
                    "Connected and credentials verified."
            );
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden ex) {
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    true,
                    false,
                    defaultModel,
                    "Anthropic API key was rejected."
            );
        } catch (HttpClientErrorException.TooManyRequests ex) {
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    true,
                    false,
                    defaultModel,
                    "Anthropic rate limit or quota reached."
            );
        } catch (Exception ex) {
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    true,
                    false,
                    defaultModel,
                    "Unable to reach Anthropic Claude (" + ex.getClass().getSimpleName() + ")."
            );
        }
    }

    private String extractText(Map<?, ?> response) {
        if (response == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Anthropic returned an empty response.");
        }
        Object contentObj = response.get("content");
        if (!(contentObj instanceof List<?> blocks) || blocks.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Anthropic response contained no content blocks.");
        }
        StringBuilder sb = new StringBuilder();
        for (Object blockObj : blocks) {
            if (blockObj instanceof Map<?, ?> block && "text".equals(block.get("type")) && block.get("text") != null) {
                if (!sb.isEmpty()) {
                    sb.append("\n\n");
                }
                sb.append(block.get("text"));
            }
        }
        String result = sb.toString().trim();
        if (result.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Anthropic returned a blank answer.");
        }
        return result;
    }

    private void sleepBackoff(int attempt) {
        try {
            Thread.sleep(750L * attempt);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Anthropic request was interrupted.");
        }
    }
}
