ALTER TABLE accounts
    ADD COLUMN auto_payment_enabled BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE otp_challenges (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    account_id BIGINT NOT NULL,
    purpose VARCHAR(40) NOT NULL,
    target_ref VARCHAR(100) NULL,
    code_hash VARCHAR(255) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    used_at DATETIME(6) NULL,
    invalidated_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_otp_challenges_account FOREIGN KEY (account_id) REFERENCES accounts (id)
);

CREATE INDEX idx_otp_challenges_account_purpose ON otp_challenges (account_id, purpose, created_at);

CREATE TABLE audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    actor_account_id BIGINT NULL,
    actor_email VARCHAR(254) NOT NULL,
    actor_role VARCHAR(32) NOT NULL,
    action VARCHAR(80) NOT NULL,
    resource_type VARCHAR(64) NOT NULL,
    resource_id VARCHAR(64) NULL,
    outcome VARCHAR(32) NOT NULL,
    details VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL
);

CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at);
CREATE INDEX idx_audit_logs_action ON audit_logs (action);
