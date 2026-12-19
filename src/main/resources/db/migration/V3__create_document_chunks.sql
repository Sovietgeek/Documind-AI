CREATE TABLE document_chunks (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    document_id     BIGINT       NOT NULL,
    chunk_index     INT          NOT NULL,
    page_number     INT          NOT NULL,
    content         LONGTEXT     NOT NULL,
    token_count     INT          NOT NULL,
    character_count INT          NOT NULL,
    content_hash    CHAR(64)     NOT NULL,
    qdrant_point_id CHAR(36)     NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_document_chunks_document
        FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT uk_document_chunks_document_index
        UNIQUE (document_id, chunk_index),
    CONSTRAINT uk_document_chunks_point_id
        UNIQUE (qdrant_point_id),
    INDEX idx_document_chunks_document_page (document_id, page_number)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE document_chunk_embeddings (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    chunk_id   BIGINT        NOT NULL,
    provider   VARCHAR(50)   NOT NULL,
    model      VARCHAR(100)  NOT NULL,
    dimensions INT           NOT NULL,
    vector     MEDIUMBLOB    NOT NULL,
    vector_hash CHAR(64)     NOT NULL,
    created_at DATETIME(6)   NOT NULL,
    updated_at DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_chunk_embeddings_chunk
        FOREIGN KEY (chunk_id) REFERENCES document_chunks (id) ON DELETE CASCADE,
    CONSTRAINT uk_chunk_embeddings_chunk
        UNIQUE (chunk_id),
    INDEX idx_chunk_embeddings_space (provider, model, dimensions)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
