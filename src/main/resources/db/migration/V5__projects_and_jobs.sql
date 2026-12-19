CREATE TABLE projects (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    generation BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    deleted_at DATETIME(6),
    FOREIGN KEY (owner_id) REFERENCES users(id),
    INDEX idx_owner_projects (owner_id, deleted_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE jobs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    kind VARCHAR(40) NOT NULL,
    dedupe_key VARCHAR(128) NOT NULL,
    state VARCHAR(16) NOT NULL DEFAULT 'QUEUED',
    attempts INT NOT NULL DEFAULT 0,
    available_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    lease_until DATETIME(6),
    lease_token CHAR(36),
    payload JSON NOT NULL,
    error_code VARCHAR(64),
    FOREIGN KEY (project_id) REFERENCES projects(id),
    UNIQUE (project_id, dedupe_key),
    INDEX idx_job_ready (state, available_at),
    INDEX idx_job_expiry (state, lease_until),
    CHECK (state IN ('QUEUED','RUNNING','DONE','FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
