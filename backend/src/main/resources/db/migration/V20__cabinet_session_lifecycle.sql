CREATE TABLE shopping_sessions (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    cabinet_id VARCHAR(64) NOT NULL,
    student_account_id BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    active_cabinet_lock VARCHAR(64) NULL UNIQUE,
    open_ack_received BOOLEAN NOT NULL DEFAULT FALSE,
    door_closed_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    iot_connected BOOLEAN NOT NULL DEFAULT TRUE,
    access_grant_ref VARCHAR(64) NULL,
    failure_reason VARCHAR(255) NULL,
    requested_at DATETIME(6) NOT NULL,
    opened_at DATETIME(6) NULL,
    closed_at DATETIME(6) NULL,
    reconciling_at DATETIME(6) NULL,
    ended_at DATETIME(6) NULL,
    expires_at DATETIME(6) NULL,
    last_heartbeat_at DATETIME(6) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_shopping_sessions_student FOREIGN KEY (student_account_id) REFERENCES accounts (id)
);

CREATE INDEX idx_shopping_sessions_cabinet_status ON shopping_sessions (cabinet_id, status);
CREATE INDEX idx_shopping_sessions_student ON shopping_sessions (student_account_id, requested_at);
CREATE INDEX idx_shopping_sessions_status_expires ON shopping_sessions (status, expires_at);

CREATE TABLE session_state_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL,
    from_status VARCHAR(32) NULL,
    to_status VARCHAR(32) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    actor_type VARCHAR(32) NOT NULL,
    actor_ref VARCHAR(64) NULL,
    note VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_session_state_logs_session FOREIGN KEY (session_id) REFERENCES shopping_sessions (id)
);

CREATE INDEX idx_session_state_logs_session ON session_state_logs (session_id, created_at);
