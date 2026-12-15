package com.exammate.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(
        name = "questions",
        indexes = {
                @Index(name = "idx_questions_paper_id", columnList = "question_paper_id")
        }
)
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String questionNumber;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String question;

    private int marks;

    private String part;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_paper_id")
    private QuestionPaper questionPaper;

    public Question() {
    }

    public Question(
            String questionNumber,
            String question,
            int marks,
            String part,
            QuestionPaper questionPaper) {

        this.questionNumber = questionNumber;
        this.question = question;
        this.marks = marks;
        this.part = part;
        this.questionPaper = questionPaper;
    }

    public Long getId() {
        return id;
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

    public QuestionPaper getQuestionPaper() {
        return questionPaper;
    }

    public void setQuestionPaper(QuestionPaper questionPaper) {
        this.questionPaper = questionPaper;
    }
}
