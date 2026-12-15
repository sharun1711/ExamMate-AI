package com.exammate.backend.dto;

import java.util.List;

public class AIModelDescriptor {

    private final String provider;
    private final String providerDisplayName;
    private final String modelId;
    private final String displayName;
    private final String description;
    private final String tier;
    private final List<String> capabilities;
    private final boolean available;
    private final boolean defaultForProvider;

    public AIModelDescriptor(
            String provider,
            String providerDisplayName,
            String modelId,
            String displayName,
            String description,
            String tier,
            List<String> capabilities,
            boolean available,
            boolean defaultForProvider) {
        this.provider = provider;
        this.providerDisplayName = providerDisplayName;
        this.modelId = modelId;
        this.displayName = displayName;
        this.description = description;
        this.tier = tier;
        this.capabilities = capabilities;
        this.available = available;
        this.defaultForProvider = defaultForProvider;
    }

    public String getProvider() {
        return provider;
    }

    public String getProviderDisplayName() {
        return providerDisplayName;
    }

    public String getModelId() {
        return modelId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public String getTier() {
        return tier;
    }

    public List<String> getCapabilities() {
        return capabilities;
    }

    public boolean isAvailable() {
        return available;
    }

    public boolean isDefaultForProvider() {
        return defaultForProvider;
    }
}
