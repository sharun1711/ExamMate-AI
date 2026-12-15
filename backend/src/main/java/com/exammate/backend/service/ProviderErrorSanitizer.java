package com.exammate.backend.service;

import java.util.regex.Pattern;

/**
 * Redacts API keys, bearer tokens, and query secrets from log and error text.
 */
final class ProviderErrorSanitizer {

    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._\\-]+");
    private static final Pattern QUERY_KEY_PATTERN = Pattern.compile("(?i)([?&](?:key|api_key|token)=)[^&\\s]+");
    private static final Pattern PREFIXED_KEY_PATTERN = Pattern.compile("\\b(?:AIza|gsk_|sk-ant-|sk-|xai-)[A-Za-z0-9._\\-]{8,}");

    private ProviderErrorSanitizer() {
    }

    static String sanitize(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String redacted = BEARER_PATTERN.matcher(text).replaceAll("Bearer [REDACTED]");
        redacted = QUERY_KEY_PATTERN.matcher(redacted).replaceAll("$1[REDACTED]");
        redacted = PREFIXED_KEY_PATTERN.matcher(redacted).replaceAll("[REDACTED]");
        return redacted;
    }
}
