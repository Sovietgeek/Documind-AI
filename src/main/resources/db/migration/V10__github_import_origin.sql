ALTER TABLE jobs
    ADD COLUMN github_repository VARCHAR(140) NULL,
    ADD COLUMN pull_number INT NULL,
    ADD COLUMN commit_sha CHAR(40) NULL,
    ADD INDEX idx_import_revision (project_id, result_revision);
