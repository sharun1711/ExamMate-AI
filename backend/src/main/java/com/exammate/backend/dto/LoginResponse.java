package com.exammate.backend.dto;

public class LoginResponse {

    private Long userId;
    private String name;
    private String email;
    private String token;

    public LoginResponse() {}

    public LoginResponse(
            Long userId,
            String name,
            String email,
            String token) {

        this.userId = userId;
        this.name = name;
        this.email = email;
        this.token = token;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }
}