-- SEC-04: Phiên bằng token do backend cấp (chỉ lưu băm SHA-256 hex, không lưu token thô).
CREATE TABLE api_token (
    token_hash  CHAR(64)     PRIMARY KEY,
    username    VARCHAR(30)  NOT NULL REFERENCES app_user(username) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ  NOT NULL,
    revoked_at  TIMESTAMPTZ
);
CREATE INDEX idx_api_token_username ON api_token (username);
CREATE INDEX idx_api_token_active   ON api_token (expires_at) WHERE revoked_at IS NULL;
