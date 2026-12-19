CREATE TABLE documents (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    user_id           BIGINT        NOT NULL,
    original_filename VARCHAR(255)  NOT NULL,
    storage_key       VARCHAR(500)  NOT NULL,
    mime_type         VARCHAR(100)  NOT NULL,
    size_bytes        BIGINT        NOT NULL,
    sha256            VARCHAR(64)   NOT NULL,
    page_count        INT           NOT NULL DEFAULT 0,
    status            VARCHAR(20)   NOT NULL,
    chunk_count       INT           NOT NULL DEFAULT 0,
    error_message     VARCHAR(1000) NULL,
    indexed_at        DATETIME(6)   NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_documents_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uk_documents_user_sha256
        UNIQUE (user_id, sha256),
    CONSTRAINT uk_documents_storage_key
        UNIQUE (storage_key),
    INDEX idx_documents_user_created (user_id, created_at),
    INDEX idx_documents_status (status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE document_pages (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    document_id     BIGINT       NOT NULL,
    page_number     INT          NOT NULL,
    content         LONGTEXT     NOT NULL,
    character_count INT          NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_document_pages_document
        FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT uk_document_pages_document_page
        UNIQUE (document_id, page_number),
    INDEX idx_document_pages_document (document_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Local-only demo owner until Phase 7 introduces authentication.
-- The password hash is intentionally unusable and must be replaced in Phase 7.
INSERT INTO users (email, password_hash, display_name, role, enabled, created_at, updated_at)
VALUES ('demo@documind.local', '!demo-account-no-login', 'Local Demo User', 'USER', TRUE,
        UTC_TIMESTAMP(6), UTC_TIMESTAMP(6));
