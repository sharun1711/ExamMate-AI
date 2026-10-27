package com.exammate.backend.dto;

public class AnswerRequest {

    private String question;
    private int marks;
    private String expectedLength;
    private String language;
    private String aiProvider;
    private boolean includeDiagram;
    private boolean includeTable;
    private boolean includeExamples;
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
}