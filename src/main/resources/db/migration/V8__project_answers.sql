CREATE TABLE project_answers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    revision_id BIGINT,
    question VARCHAR(600) NOT NULL,
    document_ids JSON NOT NULL,
    response_json JSON NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (project_id) REFERENCES projects(id),
    FOREIGN KEY (revision_id) REFERENCES source_revisions(id),
    INDEX idx_answer_history(project_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
