package com.exammate.backend.dto;

public class QuestionResponse {

    private Long id;
    private String questionNumber;
    private String question;
    private int marks;
    private String part;
    private Long questionPaperId;

    public QuestionResponse() {
    }

    public QuestionResponse(
            Long id,
            String questionNumber,
            String question,
            int marks,
            String part,
            Long questionPaperId) {

        this.id = id;
        this.questionNumber = questionNumber;
        this.question = question;
        this.marks = marks;
        this.part = part;
        this.questionPaperId = questionPaperId;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getQuestionNumber() {
        return questionNumber;
    }

    public void setQuestionNumber(String questionNumber) {
        this.questionNumber = questionNumber;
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

    public String getPart() {
        return part;
    }

    public void setPart(String part) {
        this.part = part;
    }

    public Long getQuestionPaperId() {
        return questionPaperId;
    }

    public void setQuestionPaperId(Long questionPaperId) {
        this.questionPaperId = questionPaperId;
    }
}