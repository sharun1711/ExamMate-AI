package com.exammate.backend.dto;

import java.util.List;

public class QuestionPaperUploadResponse {

    private Long questionPaperId;
    private String fileName;
    private List<Question> questions;

    public QuestionPaperUploadResponse() {
    }

    public QuestionPaperUploadResponse(
            Long questionPaperId,
            String fileName,
            List<Question> questions) {

        this.questionPaperId = questionPaperId;
        this.fileName = fileName;
        this.questions = questions;
    }

    public Long getQuestionPaperId() {
        return questionPaperId;
    }

    public void setQuestionPaperId(Long questionPaperId) {
        this.questionPaperId = questionPaperId;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public List<Question> getQuestions() {
        return questions;
    }

    public void setQuestions(List<Question> questions) {
        this.questions = questions;
    }
}