-- V2: Persistent hashed JWT blacklist and AES-256-GCM encrypted one-time OAuth2 login codes.
-- Uses IF NOT EXISTS so existing databases baselined at V1 can safely apply V2 even if ddl-auto=update already created these tables.

CREATE TABLE IF NOT EXISTS revoked_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_revoked_tokens_expires_at ON revoked_tokens (expires_at);

CREATE TABLE IF NOT EXISTS oauth2_login_codes (
    code_hash VARCHAR(64) PRIMARY KEY,
    user_id BIGINT,
    user_name VARCHAR(255),
    user_email VARCHAR(255),
    encrypted_token TEXT NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS idx_oauth2_login_codes_expires_at ON oauth2_login_codes (expires_at);
