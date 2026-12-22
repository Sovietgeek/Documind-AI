-- The payload lives only until the document has been stored or the job fails.
CREATE TABLE pdf_tasks (
    id CHAR(36) PRIMARY KEY,
    project_id BIGINT NOT NULL,
    filename VARCHAR(255) NOT NULL,
    digest CHAR(64) NOT NULL,
    payload LONGBLOB,
    previous_id BIGINT,
    document_id BIGINT,
    state VARCHAR(20) NOT NULL,
    message VARCHAR(300) NOT NULL DEFAULT '',
    seen BOOLEAN NOT NULL DEFAULT FALSE,
    token CHAR(36),
    lease_until DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX queue_order (state, lease_until, created_at),
    INDEX inbox (project_id, created_at),
    FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    FOREIGN KEY (previous_id) REFERENCES documents(id) ON DELETE CASCADE,
    FOREIGN KEY (document_id) REFERENCES documents(id) ON DELETE CASCADE
) ENGINE=InnoDB;
