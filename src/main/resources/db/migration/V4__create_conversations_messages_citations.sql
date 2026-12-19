CREATE TABLE conversations (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT       NOT NULL,
    document_id   BIGINT       NULL,
    document_name VARCHAR(255) NOT NULL,
    title         VARCHAR(200) NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_conversations_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_conversations_document
        FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE SET NULL,
    INDEX idx_conversations_user_updated (user_id, updated_at),
    INDEX idx_conversations_document_updated (document_id, updated_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE messages (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    conversation_id   BIGINT       NOT NULL,
    role              VARCHAR(20)  NOT NULL,
    content           LONGTEXT     NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    model             VARCHAR(100) NULL,
    prompt_tokens     INT          NULL,
    completion_tokens INT          NULL,
    latency_ms        INT          NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_messages_conversation
        FOREIGN KEY (conversation_id) REFERENCES conversations (id) ON DELETE CASCADE,
    INDEX idx_messages_conversation_created (conversation_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE message_citations (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    message_id      BIGINT        NOT NULL,
    chunk_id        BIGINT        NULL,
    document_id     BIGINT        NULL,
    document_name   VARCHAR(255)  NOT NULL,
    page_number     INT           NOT NULL,
    chunk_index     INT           NOT NULL,
    source_rank     INT           NOT NULL,
    score           DECIMAL(7,6)  NOT NULL,
    snippet         TEXT          NOT NULL,
    cited           BOOLEAN       NOT NULL,
    qdrant_point_id CHAR(36)      NULL,
    content_hash    CHAR(64)      NULL,
    created_at      DATETIME(6)   NOT NULL,
    updated_at      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_message_citations_message
        FOREIGN KEY (message_id) REFERENCES messages (id) ON DELETE CASCADE,
    CONSTRAINT fk_message_citations_chunk
        FOREIGN KEY (chunk_id) REFERENCES document_chunks (id) ON DELETE SET NULL,
    CONSTRAINT fk_message_citations_document
        FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE SET NULL,
    INDEX idx_message_citations_message (message_id),
    INDEX idx_message_citations_chunk (chunk_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
