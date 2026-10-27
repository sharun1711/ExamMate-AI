package com.exammate.backend.dto;

public class AnswerResponse {

    private String question;
    private int marks;
    private String provider;
    private String answer;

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

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }
}