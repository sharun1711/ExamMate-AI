package com.exammate.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "answers",
        indexes = {
                @Index(name = "idx_answers_user_id", columnList = "user_id"),
                @Index(name = "idx_answers_question_id", columnList = "question_id")
        }
)
public class Answer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    private Question questionEntity;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    private int marks;

    private String provider;

    @Column(length = 120)
    private String modelUsed;

    @Column(columnDefinition = "TEXT")
    private String answer;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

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
        if (questionEntity != null && questionEntity.getQuestionPaper() != null) {
            this.user = questionEntity.getQuestionPaper().getUser();
        }
    }

    public Answer(
            String question,
            int marks,
            String provider,
            String answer,
            Question questionEntity,
            User user) {
        this(question, marks, provider, null, answer, questionEntity, user);
    }

    public Answer(
            String question,
            int marks,
            String provider,
            String modelUsed,
            String answer,
            Question questionEntity,
            User user) {
        this.question = question;
        this.marks = marks;
        this.provider = provider;
        this.modelUsed = modelUsed;
        this.answer = answer;
        this.questionEntity = questionEntity;
        this.user = user;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public boolean isOwnedBy(Long ownerUserId) {
        if (ownerUserId == null) {
            return false;
        }
        if (user != null && ownerUserId.equals(user.getId())) {
            return true;
        }
        return questionEntity != null
                && questionEntity.getQuestionPaper() != null
                && questionEntity.getQuestionPaper().getUser() != null
                && ownerUserId.equals(questionEntity.getQuestionPaper().getUser().getId());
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

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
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

    public String getModelUsed() {
        return modelUsed;
    }

    public void setModelUsed(String modelUsed) {
        this.modelUsed = modelUsed;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
