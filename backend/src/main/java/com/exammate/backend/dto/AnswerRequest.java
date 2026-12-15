package com.exammate.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AnswerRequest {

    @NotBlank(message = "Question is required.")
    @Size(max = 5000, message = "Question must not exceed 5000 characters.")
    private String question;

    @Min(value = 1, message = "Marks must be at least 1.")
    @Max(value = 100, message = "Marks must not exceed 100.")
    private int marks = 13;

    private String expectedLength = "3 pages";
    private String language = "Simple English";
    private String aiProvider = "gemini";
    private String model;
    private boolean includeDiagram = true;
    private boolean includeTable = true;
    private boolean includeExamples = true;
    private boolean allowFallback = true;
    private Long questionId;

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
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

    public String getExpectedLength() {
        return expectedLength;
    }

    public void setExpectedLength(String expectedLength) {
        this.expectedLength = expectedLength;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getAiProvider() {
        return aiProvider;
    }

    public void setAiProvider(String aiProvider) {
        this.aiProvider = aiProvider;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public boolean isIncludeDiagram() {
        return includeDiagram;
    }

    public void setIncludeDiagram(boolean includeDiagram) {
        this.includeDiagram = includeDiagram;
    }

    public boolean isIncludeTable() {
        return includeTable;
    }

    public void setIncludeTable(boolean includeTable) {
        this.includeTable = includeTable;
    }

    public boolean isIncludeExamples() {
        return includeExamples;
    }

    public void setIncludeExamples(boolean includeExamples) {
        this.includeExamples = includeExamples;
    }

    public boolean isAllowFallback() {
        return allowFallback;
    }

    public void setAllowFallback(boolean allowFallback) {
        this.allowFallback = allowFallback;
    }
}
