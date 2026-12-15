package com.exammate.backend.dto;

import jakarta.validation.constraints.NotBlank;

public class OAuthCodeExchangeRequest {

    @NotBlank(message = "Authorization code is required.")
    private String code;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }
}
