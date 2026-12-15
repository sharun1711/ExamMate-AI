package com.exammate.backend.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Normalizes postgres:// or postgresql:// connection strings (such as Render's DATABASE_URL)
 * into a JDBC URL and extracts embedded credentials if separate credentials are not set.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String databaseUrl = environment.getProperty("DATABASE_URL");
        if (databaseUrl == null || databaseUrl.isBlank()) {
            return;
        }

        String trimmed = databaseUrl.trim();
        if (!trimmed.startsWith("postgres://") && !trimmed.startsWith("postgresql://")) {
            return;
        }

        try {
            URI uri = URI.create(trimmed);
            String host = uri.getHost();
            int port = uri.getPort();
            String path = uri.getPath();
            String query = uri.getQuery();

            if (host == null || path == null || path.isBlank()) {
                return;
            }

            StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://")
                    .append(host);
            if (port > 0) {
                jdbcUrl.append(":").append(port);
            }
            jdbcUrl.append(path);
            if (query != null && !query.isBlank()) {
                jdbcUrl.append("?").append(query);
            }

            Map<String, Object> overrides = new HashMap<>();
            overrides.put("spring.datasource.url", jdbcUrl.toString());

            String userInfo = uri.getRawUserInfo();
            if (userInfo != null && !userInfo.isBlank()) {
                String[] parts = userInfo.split(":", 2);
                String existingUser = environment.getProperty("DATABASE_USERNAME");
                if ((existingUser == null || existingUser.isBlank()) && parts.length >= 1) {
                    overrides.put("spring.datasource.username", URLDecoder.decode(parts[0], StandardCharsets.UTF_8));
                }
                String existingPassword = environment.getProperty("DATABASE_PASSWORD");
                if ((existingPassword == null || existingPassword.isBlank()) && parts.length == 2) {
                    overrides.put("spring.datasource.password", URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
                }
            }

            environment.getPropertySources().addFirst(new MapPropertySource("normalizedDatabaseUrl", overrides));
        } catch (IllegalArgumentException ignored) {
            // Fall back to standard Spring Boot datasource property binding
        }
    }
}
