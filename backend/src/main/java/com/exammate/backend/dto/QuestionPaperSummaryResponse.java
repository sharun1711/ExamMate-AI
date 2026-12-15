package com.exammate.backend.dto;

import java.time.LocalDateTime;

public class QuestionPaperSummaryResponse {

    private final Long id;
    private final String fileName;
    private final long questionCount;
    private final LocalDateTime createdAt;

    public QuestionPaperSummaryResponse(
            Long id,
            String fileName,
            long questionCount,
            LocalDateTime createdAt) {
        this.id = id;
        this.fileName = fileName;
        this.questionCount = questionCount;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getFileName() {
        return fileName;
    }

    public long getQuestionCount() {
        return questionCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
