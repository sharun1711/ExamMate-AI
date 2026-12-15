package com.exammate.backend.service;

import com.exammate.backend.dto.ProviderHealthStatus;
import com.exammate.backend.exception.ApiException;
import com.google.genai.Client;
import com.google.genai.types.GenerateContentResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.util.Locale;
import java.util.concurrent.TimeoutException;

@Service
public class GeminiService implements AIProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);
    private static final int MAX_ATTEMPTS = 2;

    private final String defaultModel;
    private final boolean configured;
    private final Client client;

    public GeminiService(
            @Value("${gemini.api.key:}") String apiKey,
            @Value("${gemini.model:gemini-3.8-flash}") String model) {
        this.defaultModel = (model == null || model.isBlank()) ? "gemini-3.8-flash" : model.trim();
        this.configured = apiKey != null && !apiKey.isBlank();
        this.client = this.configured
                ? Client.builder().apiKey(apiKey.trim()).build()
                : null;
    }

    @Override
    public String getProviderName() {
        return "gemini";
    }

    @Override
    public String getDisplayName() {
        return "Google Gemini";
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
        if (!configured || client == null) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Google Gemini is not configured. Please set GEMINI_API_KEY or switch to another provider."
            );
        }

        String resolvedModel = (modelId == null || modelId.isBlank()) ? defaultModel : modelId.trim();

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                GenerateContentResponse response = client.models.generateContent(resolvedModel, prompt, null);
                String text = response != null ? response.text() : null;
                if (text == null || text.isBlank()) {
                    throw new ApiException(
                            HttpStatus.BAD_GATEWAY,
                            "Gemini returned an empty response. Please try again."
                    );
                }
                return text;
            } catch (ApiException ex) {
                throw ex;
            } catch (Exception ex) {
                String lower = collectLowerCauseInfo(ex);

                if (lower.contains("429")
                        || lower.contains("resource_exhausted")
                        || lower.contains("quota")
                        || lower.contains("rate limit")
                        || lower.contains("rate_limit")
                        || lower.contains("too many requests")
                        || lower.contains("generate_content_free_tier_requests")) {
                    throw new ApiException(
                            HttpStatus.TOO_MANY_REQUESTS,
                            "Gemini API quota or rate limit has been reached. Please wait or switch to another provider."
                    );
                }

                if (lower.contains("api_key_invalid")
                        || lower.contains("api key not valid")
                        || lower.contains("401")
                        || lower.contains("403")
                        || lower.contains("permission_denied")
                        || lower.contains("unauthenticated")) {
                    throw new ApiException(
                            HttpStatus.BAD_GATEWAY,
                            "Gemini API authentication failed. Please check the configured API key."
                    );
                }

                if (lower.contains("404") || lower.contains("not_found") || lower.contains("no longer available")) {
                    log.warn("Configured Gemini model '{}' returned not found.", resolvedModel);
                    throw new ApiException(
                            HttpStatus.BAD_GATEWAY,
                            "The selected Gemini model (" + resolvedModel + ") is unavailable for this account."
                    );
                }

                if (isTimeoutFailure(ex, lower)) {
                    throw new ApiException(
                            HttpStatus.GATEWAY_TIMEOUT,
                            "Timed out connecting to Google Gemini. Please try again."
                    );
                }

                boolean temporaryError = isNetworkOrServerFailure(ex, lower);

                if (!temporaryError) {
                    log.warn("Gemini call failed with {}: {}",
                            ex.getClass().getSimpleName(), ProviderErrorSanitizer.sanitize(ex.getMessage()));
                    throw new ApiException(
                            HttpStatus.BAD_GATEWAY,
                            "Unable to get a response from Gemini AI. Please try again or switch providers."
                    );
                }

                if (attempt == MAX_ATTEMPTS) {
                    throw new ApiException(
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "Gemini is temporarily unavailable. Please try again later or switch providers."
                    );
                }

                long delayMs = (long) Math.pow(2, attempt - 1) * 1000L;
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                    throw new ApiException(
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "Answer generation was interrupted. Please try again."
                    );
                }
            }
        }

        throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to generate answer with Gemini.");
    }

    private String collectLowerCauseInfo(Throwable ex) {
        StringBuilder sb = new StringBuilder();
        Throwable current = ex;
        int depth = 0;
        while (current != null && depth < 8) {
            sb.append(current.getClass().getSimpleName()).append(' ');
            if (current.getMessage() != null) {
                sb.append(current.getMessage()).append(' ');
            }
            current = current.getCause();
            depth++;
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private boolean isTimeoutFailure(Throwable ex, String lower) {
        Throwable current = ex;
        int depth = 0;
        while (current != null && depth < 8) {
            if (current instanceof SocketTimeoutException
                    || current instanceof HttpTimeoutException
                    || current instanceof TimeoutException) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return lower.contains("timeout")
                || lower.contains("timed out")
                || lower.contains("deadline_exceeded")
                || lower.contains("504")
                || lower.contains("gateway timeout");
    }

    private boolean isNetworkOrServerFailure(Throwable ex, String lower) {
        Throwable current = ex;
        int depth = 0;
        while (current != null && depth < 8) {
            if (current instanceof ConnectException || current instanceof UnknownHostException) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return lower.contains("500")
                || lower.contains("502")
                || lower.contains("503")
                || lower.contains("unavailable")
                || lower.contains("temporarily")
                || lower.contains("high demand")
                || lower.contains("overloaded")
                || lower.contains("internal")
                || lower.contains("bad gateway")
                || lower.contains("connection reset")
                || lower.contains("connection refused");
    }

    @Override
    public ProviderHealthStatus checkHealth() {
        if (!configured || client == null) {
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    false,
                    false,
                    defaultModel,
                    "GEMINI_API_KEY is not configured on the server."
            );
        }

        try {
            client.models.get(defaultModel, null);
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    true,
                    true,
                    defaultModel,
                    "Connected and model '" + defaultModel + "' verified."
            );
        } catch (Exception ex) {
            String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            String lower = msg.toLowerCase(Locale.ROOT);
            String safeMessage = lower.contains("api_key_invalid") || lower.contains("401") || lower.contains("403")
                    ? "Gemini API key was rejected."
                    : lower.contains("429") || lower.contains("quota")
                        ? "Gemini quota limit currently reached."
                        : "Gemini health check failed (" + ex.getClass().getSimpleName() + ").";
            return new ProviderHealthStatus(
                    getProviderName(),
                    getDisplayName(),
                    true,
                    false,
                    defaultModel,
                    safeMessage
            );
        }
    }
}
