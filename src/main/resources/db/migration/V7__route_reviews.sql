CREATE TABLE route_bindings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    guide_label VARCHAR(512) NOT NULL,
    handler VARCHAR(512) NOT NULL,
    retired_at DATETIME(6),
    FOREIGN KEY (project_id) REFERENCES projects(id),
    INDEX active_bindings (project_id, retired_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE route_checks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    binding_id BIGINT NOT NULL,
    revision_id BIGINT NOT NULL,
    guide_id BIGINT,
    code_id BIGINT,
    outcome VARCHAR(32) NOT NULL,
    state VARCHAR(24) NOT NULL,
    fingerprint CHAR(64),
    checked_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (binding_id) REFERENCES route_bindings(id),
    FOREIGN KEY (revision_id) REFERENCES source_revisions(id),
    FOREIGN KEY (guide_id) REFERENCES route_evidence(id),
    FOREIGN KEY (code_id) REFERENCES route_evidence(id),
    UNIQUE (binding_id, revision_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE route_reviews (
    check_id BIGINT PRIMARY KEY,
    actor_id BIGINT NOT NULL,
    decision VARCHAR(12) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    reviewed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (check_id) REFERENCES route_checks(id),
    FOREIGN KEY (actor_id) REFERENCES users(id),
    CHECK (decision IN ('CONFIRMED', 'DISMISSED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
