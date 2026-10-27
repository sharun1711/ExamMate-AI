package com.exammate.backend.dto;

public class AnswerHistoryResponse {

    private Long id;
    private String question;
    private int marks;
    private String provider;
    private String answer;
    private String questionNumber;

    public AnswerHistoryResponse() {
    }

    public AnswerHistoryResponse(
            Long id,
            String question,
            int marks,
            String provider,
            String answer,
            String questionNumber) {

        this.id = id;
        this.question = question;
        this.marks = marks;
        this.provider = provider;
        this.answer = answer;
        this.questionNumber = questionNumber;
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

    public String getAnswer() {
        return answer;
    }

    public String getQuestionNumber() {
        return questionNumber;
    }
}