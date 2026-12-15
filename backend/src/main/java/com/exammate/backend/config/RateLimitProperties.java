package com.exammate.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Configurable API rate-limit settings backed by environment variables.
 *
 * <p>Note: Rate-limit counters are stored in-memory per JVM and are intended for
 * single-instance deployments only. Multi-instance deployments require a shared store
 * such as Redis.</p>
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;
    private String trustedProxies = "";
    private EndpointLimit login = new EndpointLimit(10, 60);
    private EndpointLimit register = new EndpointLimit(8, 60);
    private EndpointLimit generate = new EndpointLimit(20, 60);
    private EndpointLimit upload = new EndpointLimit(10, 60);
    private EndpointLimit aiHealth = new EndpointLimit(12, 60);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getTrustedProxies() {
        return trustedProxies;
    }

    public void setTrustedProxies(String trustedProxies) {
        this.trustedProxies = trustedProxies == null ? "" : trustedProxies;
    }

    public List<String> getTrustedProxyList() {
        if (trustedProxies == null || trustedProxies.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        Arrays.stream(trustedProxies.split(","))
                .map(String::trim)
                .filter(entry -> !entry.isEmpty())
                .forEach(result::add);
        return List.copyOf(result);
    }

    public EndpointLimit getLogin() {
        return login;
    }

    public void setLogin(EndpointLimit login) {
        this.login = login;
    }

    public EndpointLimit getRegister() {
        return register;
    }

    public void setRegister(EndpointLimit register) {
        this.register = register;
    }

    public EndpointLimit getGenerate() {
        return generate;
    }

    public void setGenerate(EndpointLimit generate) {
        this.generate = generate;
    }

    public EndpointLimit getUpload() {
        return upload;
    }

    public void setUpload(EndpointLimit upload) {
        this.upload = upload;
    }

    public EndpointLimit getAiHealth() {
        return aiHealth;
    }

    public void setAiHealth(EndpointLimit aiHealth) {
        this.aiHealth = aiHealth;
    }

    public static class EndpointLimit {
        private int maxRequests;
        private int windowSeconds;

        public EndpointLimit() {
        }

        public EndpointLimit(int maxRequests, int windowSeconds) {
            this.maxRequests = maxRequests;
            this.windowSeconds = windowSeconds;
        }

        public int getMaxRequests() {
            return maxRequests;
        }

        public void setMaxRequests(int maxRequests) {
            this.maxRequests = Math.max(1, maxRequests);
        }

        public int getWindowSeconds() {
            return windowSeconds;
        }

        public void setWindowSeconds(int windowSeconds) {
            this.windowSeconds = Math.max(1, windowSeconds);
        }
    }
}
