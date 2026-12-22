-- Keep the original document rows immutable so historical page links still work.
CREATE TABLE pdf_versions (
    project_id BIGINT NOT NULL,
    previous_id BIGINT NOT NULL,
    current_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (project_id, current_id),
    UNIQUE KEY one_successor (project_id, previous_id),
    FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    FOREIGN KEY (previous_id) REFERENCES documents(id) ON DELETE CASCADE,
    FOREIGN KEY (current_id) REFERENCES documents(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE answer_rechecks (
    project_id BIGINT NOT NULL,
    current_id BIGINT NOT NULL,
    answer_id BIGINT NOT NULL,
    verdict VARCHAR(24) NOT NULL,
    before_json JSON NOT NULL,
    after_json JSON NOT NULL,
    PRIMARY KEY (project_id, current_id, answer_id),
    FOREIGN KEY (project_id, current_id) REFERENCES pdf_versions(project_id, current_id) ON DELETE CASCADE,
    FOREIGN KEY (answer_id) REFERENCES project_answers(id) ON DELETE CASCADE
) ENGINE=InnoDB;
