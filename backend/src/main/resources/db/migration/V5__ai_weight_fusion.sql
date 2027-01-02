CREATE TABLE fusion_sessions (
    id VARCHAR(64) NOT NULL PRIMARY KEY,
    cabinet_id VARCHAR(64) NOT NULL,
    demo BOOLEAN NOT NULL,
    open BOOLEAN NOT NULL,
    created_ms BIGINT NOT NULL,
    references_json VARCHAR(4000) NOT NULL,
    tolerance DOUBLE NOT NULL,
    stable_band DOUBLE NOT NULL
);
CREATE TABLE fusion_ai_events (
    id VARCHAR(128) NOT NULL PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL,
    track_id INT NULL,
    sku VARCHAR(64) NOT NULL,
    action VARCHAR(16) NOT NULL,
    occurred_ms BIGINT NOT NULL,
    confidence DOUBLE NOT NULL,
    INDEX idx_fusion_event_session (session_id, occurred_ms),
    CONSTRAINT fk_fusion_event_session FOREIGN KEY (session_id) REFERENCES fusion_sessions(id)
);
CREATE TABLE fusion_weight_samples (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL,
    observed_ms BIGINT NOT NULL,
    grams DOUBLE NOT NULL,
    CONSTRAINT uq_fusion_weight_time UNIQUE (session_id, observed_ms),
    CONSTRAINT fk_fusion_weight_session FOREIGN KEY (session_id) REFERENCES fusion_sessions(id)
);
