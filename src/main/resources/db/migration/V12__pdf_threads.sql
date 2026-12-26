ALTER TABLE project_answers
    ADD COLUMN thread_id CHAR(36),
    ADD COLUMN turn_number INT,
    ADD UNIQUE INDEX uq_thread_turn (project_id, thread_id, turn_number);

-- Each existing PDF question was independent. Preserve it as a separate chat.
UPDATE project_answers SET thread_id = UUID(), turn_number = 1
WHERE revision_id IS NULL AND JSON_LENGTH(document_ids) > 0;

UPDATE project_answers SET response_json = JSON_SET(response_json,
    '$.threadId', thread_id, '$.turnNumber', turn_number)
WHERE thread_id IS NOT NULL;
