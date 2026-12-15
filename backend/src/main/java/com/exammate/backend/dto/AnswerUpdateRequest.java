package com.exammate.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AnswerUpdateRequest {

    @NotBlank(message = "Answer text is required.")
    @Size(max = 100000, message = "Answer must not exceed 100000 characters.")
    private String answer;

    @Size(max = 5000, message = "Question must not exceed 5000 characters.")
    private String question;

    @Min(value = 1, message = "Marks must be at least 1.")
    @Max(value = 100, message = "Marks must not exceed 100.")
    private Integer marks;

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public Integer getMarks() {
        return marks;
    }

    public void setMarks(Integer marks) {
        this.marks = marks;
    }
}
