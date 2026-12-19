package com.documind.operations;

import com.documind.storage.FileStorage;
import com.documind.vector.VectorIndexingService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class PdfCleanup {
    private record Task(long documentId, long ownerId, String storageKey) {}
    private final JdbcClient db;
    private final FileStorage storage;
    private final VectorIndexingService index;

    PdfCleanup(JdbcClient db, FileStorage storage, VectorIndexingService index) {
        this.db = db;
        this.storage = storage;
        this.index = index;
    }

    @Scheduled(fixedDelay = 3000)
    public void process() {
        db.sql("""
                SELECT document_id, owner_id, storage_key FROM pdf_cleanup
                WHERE available_at <= NOW(6) ORDER BY available_at LIMIT 5
                """).query(Task.class).list().forEach(this::remove);
    }

    private void remove(Task task) {
        try {
            storage.delete(task.storageKey());
            index.removePoints(task.documentId(), task.ownerId());
            db.sql("DELETE FROM pdf_cleanup WHERE document_id = ?").param(task.documentId()).update();
        } catch (RuntimeException unavailable) {
            // Both remote operations are idempotent. Retain the task until both succeed.
            db.sql("""
                    UPDATE pdf_cleanup SET available_at = TIMESTAMPADD(SECOND, LEAST(600, 5 * POW(2, LEAST(attempts,7))), NOW(6)),
                    attempts = attempts + 1 WHERE document_id = ?
                    """).param(task.documentId()).update();
        }
    }
}
