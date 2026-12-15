package com.exammate.backend.dto;

import java.time.LocalDateTime;

public class AnswerResponse {

    private Long id;
    private String question;
    private int marks;
    private String provider;
    private String model;
    private String answer;
    private boolean fallbackUsed;
    private LocalDateTime createdAt;

    public AnswerResponse() {
    }

    public AnswerResponse(
            String question,
            int marks,
            String provider,
            String answer) {
        this.question = question;
        this.marks = marks;
        this.provider = provider;
        this.answer = answer;
    }

    public AnswerResponse(
            Long id,
            String question,
            int marks,
            String provider,
            String answer,
            boolean fallbackUsed,
            LocalDateTime createdAt) {
        this(id, question, marks, provider, null, answer, fallbackUsed, createdAt);
    }

    public AnswerResponse(
            Long id,
            String question,
            int marks,
            String provider,
            String model,
            String answer,
            boolean fallbackUsed,
            LocalDateTime createdAt) {
        this.id = id;
        this.question = question;
        this.marks = marks;
        this.provider = provider;
        this.model = model;
        this.answer = answer;
        this.fallbackUsed = fallbackUsed;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public int getMarks() {
        return marks;
    }

    public void setMarks(int marks) {
        this.marks = marks;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public boolean isFallbackUsed() {
        return fallbackUsed;
    }

    public void setFallbackUsed(boolean fallbackUsed) {
        this.fallbackUsed = fallbackUsed;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
