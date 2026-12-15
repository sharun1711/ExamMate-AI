package com.exammate.backend.entity;

import jakarta.persistence.*;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

@Entity
@Table(
        name = "oauth2_login_codes",
        indexes = {
                @Index(name = "idx_oauth2_login_codes_expires_at", columnList = "expires_at")
        }
)
public class OAuth2LoginCode implements Persistable<String> {

    @Id
    @Column(name = "code_hash", length = 64, nullable = false, updatable = false)
    private String codeHash;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "user_name", length = 255)
    private String userName;

    @Column(name = "user_email", length = 255)
    private String userEmail;

    @Column(name = "encrypted_token", columnDefinition = "TEXT", nullable = false)
    private String encryptedToken;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "consumed", nullable = false)
    private boolean consumed;

    @Transient
    private boolean isNew = true;

    public OAuth2LoginCode() {
    }

    public OAuth2LoginCode(
            String codeHash,
            Long userId,
            String userName,
            String userEmail,
            String encryptedToken,
            Instant expiresAt,
            Instant createdAt) {
        this.codeHash = codeHash;
        this.userId = userId;
        this.userName = userName;
        this.userEmail = userEmail;
        this.encryptedToken = encryptedToken;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.consumed = false;
        this.isNew = true;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    @Override
    public String getId() {
        return codeHash;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUserName() {
        return userName;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public String getEncryptedToken() {
        return encryptedToken;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isConsumed() {
        return consumed;
    }
}
