package com.exammate.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "answers")
public class Answer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "TEXT")
  private String question;

@ManyToOne
@JoinColumn(name = "question_id")
private Question questionEntity;

private int marks;

    private String provider;

    @Column(columnDefinition = "TEXT")
    private String answer;

    public Answer() {
    }

    public Answer(String question, int marks, String provider, String answer) {
        this.question = question;
        this.marks = marks;
        this.provider = provider;
        this.answer = answer;
    }
    public Answer(
        String question,
        int marks,
        String provider,
        String answer,
        Question questionEntity) {

    this.question = question;
    this.marks = marks;
    this.provider = provider;
    this.answer = answer;
    this.questionEntity = questionEntity;
}

    public Long getId() {
        return id;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }
    public Question getQuestionEntity() {
    return questionEntity;
}

public void setQuestionEntity(Question questionEntity) {
    this.questionEntity = questionEntity;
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