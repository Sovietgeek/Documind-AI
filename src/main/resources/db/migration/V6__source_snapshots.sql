CREATE TABLE source_revisions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    digest CHAR(64) NOT NULL,
    release_label VARCHAR(80) NOT NULL,
    file_count INT NOT NULL,
    skipped_count INT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (project_id) REFERENCES projects(id),
    UNIQUE (project_id, digest)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE source_files (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    revision_id BIGINT NOT NULL,
    path VARCHAR(512) COLLATE utf8mb4_bin NOT NULL,
    body MEDIUMTEXT NOT NULL,
    issue VARCHAR(200),
    FOREIGN KEY (revision_id) REFERENCES source_revisions(id) ON DELETE CASCADE,
    UNIQUE (revision_id, path)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE route_evidence (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    file_id BIGINT NOT NULL,
    kind VARCHAR(10) NOT NULL,
    label MEDIUMTEXT NOT NULL,
    verb VARCHAR(10),
    path MEDIUMTEXT,
    first_line INT NOT NULL,
    last_line INT NOT NULL,
    issue VARCHAR(200),
    FOREIGN KEY (file_id) REFERENCES source_files(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
