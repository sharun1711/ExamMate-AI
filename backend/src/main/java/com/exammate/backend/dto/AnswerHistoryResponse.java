package com.exammate.backend.dto;

import java.time.LocalDateTime;

public class AnswerHistoryResponse {

    private Long id;
    private String question;
    private int marks;
    private String provider;
    private String model;
    private String answer;
    private String questionNumber;
    private Long questionId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public AnswerHistoryResponse() {
    }

    public AnswerHistoryResponse(
            Long id,
            String question,
            int marks,
            String provider,
            String answer,
            String questionNumber) {
        this(id, question, marks, provider, answer, questionNumber, null, null, null);
    }

    public AnswerHistoryResponse(
            Long id,
            String question,
            int marks,
            String provider,
            String answer,
            String questionNumber,
            Long questionId,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {
        this(id, question, marks, provider, null, answer, questionNumber, questionId, createdAt, updatedAt);
    }

    public AnswerHistoryResponse(
            Long id,
            String question,
            int marks,
            String provider,
            String model,
            String answer,
            String questionNumber,
            Long questionId,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {
        this.id = id;
        this.question = question;
        this.marks = marks;
        this.provider = provider;
        this.model = model;
        this.answer = answer;
        this.questionNumber = questionNumber;
        this.questionId = questionId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public String getQuestion() {
        return question;
    }

    public int getMarks() {
        return marks;
    }

    public String getProvider() {
        return provider;
    }

    public String getModel() {
        return model;
    }

    public String getAnswer() {
        return answer;
    }

    public String getQuestionNumber() {
        return questionNumber;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
