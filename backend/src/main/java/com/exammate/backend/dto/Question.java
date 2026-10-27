package com.exammate.backend.dto;

public class Question {

    private String questionNumber;
    private String question;
    private int marks;
    private String part;

    public Question() {
    }

    public Question(
            String questionNumber,
            String question,
            int marks,
            String part) {

        this.questionNumber = questionNumber;
        this.question = question;
        this.marks = marks;
        this.part = part;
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
}