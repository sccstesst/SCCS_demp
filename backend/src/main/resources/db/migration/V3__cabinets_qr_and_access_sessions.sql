CREATE TABLE locations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    building VARCHAR(120) NOT NULL,
    floor VARCHAR(32) NULL,
    room VARCHAR(64) NULL
);

CREATE TABLE cabinets (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    qr_token VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(32) NOT NULL,
    location_id BIGINT NOT NULL,
    CONSTRAINT fk_cabinets_location FOREIGN KEY (location_id) REFERENCES locations(id)
);

CREATE TABLE cabinet_access_sessions (
    cabinet_id BIGINT NOT NULL PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL UNIQUE,
    account_id BIGINT NOT NULL,
    state VARCHAR(32) NOT NULL,
    started_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_access_session_cabinet FOREIGN KEY (cabinet_id) REFERENCES cabinets(id),
    CONSTRAINT fk_access_session_account FOREIGN KEY (account_id) REFERENCES accounts(id)
);
