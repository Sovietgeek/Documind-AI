package com.documind.knowledge;

import com.documind.dto.DocumentResponse;
import com.documind.entity.DocumentStatus;
import com.documind.exception.ApiException;
import com.documind.service.DocumentService;
import com.documind.service.PdfUploadValidator.ValidatedPdfFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@Component
@Profile("!demo")
class PdfTaskWorker {
    private static final Logger log = LoggerFactory.getLogger(PdfTaskWorker.class);
    private record Lease(String id, String token) {}
    private record Work(long project, String email, long owner, String filename, String digest,
                        Long previous, Long document) {}

    private final JdbcClient db;
    private final DocumentService documents;
    private final PdfVersions versions;
    private final AtomicReference<Lease> active = new AtomicReference<>();

    PdfTaskWorker(JdbcClient db, DocumentService documents, PdfVersions versions) {
        this.db = db;
        this.documents = documents;
        this.versions = versions;
    }

    // Keep one local model job active. The scheduler stays free to renew leases and run other tasks.
    @Scheduled(fixedDelay = 1500)
    void tick() {
        Lease running = active.get();
        if (running != null) {
            db.sql("UPDATE pdf_tasks SET lease_until = NOW(6) + INTERVAL 2 MINUTE WHERE id = ? AND token = ?")
                    .params(running.id(), running.token()).update();
            return;
        }
        db.sql("""
                SELECT id FROM pdf_tasks WHERE state = 'QUEUED' OR lease_until < NOW(6)
                ORDER BY created_at LIMIT 1
                """).query(String.class).optional().ifPresent(this::claim);
    }

    private void claim(String id) {
        Lease lease = new Lease(id, UUID.randomUUID().toString());
        int claimed = db.sql("""
                UPDATE pdf_tasks SET state = IF(document_id IS NULL, 'INDEXING', 'RECHECKING'),
                    token = ?, lease_until = NOW(6) + INTERVAL 2 MINUTE
                WHERE id = ? AND (state = 'QUEUED' OR lease_until < NOW(6))
                """).params(lease.token(), id).update();
        if (claimed == 1) {
            active.set(lease);
            Thread.startVirtualThread(() -> run(lease));
        }
    }

    private void run(Lease lease) {
        try {
            var work = db.sql("""
                    SELECT t.project_id AS project, u.email, u.id AS owner, t.filename, t.digest,
                           t.previous_id AS previous, t.document_id AS document
                    FROM pdf_tasks t JOIN projects p ON p.id = t.project_id JOIN users u ON u.id = p.owner_id
                    WHERE t.id = ? AND t.token = ? AND p.deleted_at IS NULL
                    """).params(lease.id(), lease.token()).query(Work.class).single();

            // Resolve identity from the persisted project, never from the upload form or an expired session.
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(work.email(), null, List.of()));
            SecurityContextHolder.setContext(context);

            var doc = index(lease, work);
            String stage = work.previous() == null ? "INDEXING" : "RECHECKING";
            if (db.sql("""
                    UPDATE pdf_tasks SET document_id = ?, payload = NULL, state = ?
                    WHERE id = ? AND token = ?
                    """).params(doc.id(), stage, lease.id(), lease.token()).update() != 1) return;

            if (doc.status() != DocumentStatus.INDEXED) {
                finish(lease, "FAILED", "Indexing failed. Check the PDF in your library.");
                return;
            }
            String message = "Ready to ask questions";
            if (work.previous() != null) {
                var update = new PdfVersions.Update(work.previous(), doc.id());
                // A restart may occur after publication but before the notification is committed.
                var report = versions.list(work.project()).contains(update)
                        ? versions.report(work.project(), doc.id()) : versions.publish(work.project(), update);
                long changed = report.stream().filter(r -> r.verdict().equals("CHANGED")).count();
                message = report.size() + " rechecked · " + changed + " changed";
            }
            finish(lease, "DONE", message);
        } catch (ApiException e) {
            finish(lease, "FAILED", e.getStatus().is4xxClientError() ? e.getMessage() : "Could not process this PDF.");
        } catch (RuntimeException e) {
            log.warn("PDF task {} failed ({})", lease.id(), e.getClass().getSimpleName());
            finish(lease, "FAILED", "Processing failed. Check your library and try again.");
        } finally {
            SecurityContextHolder.clearContext();
            active.compareAndSet(lease, null);
        }
    }

    private DocumentResponse index(Lease lease, Work work) {
        // Resume safely if a restart interrupted the handoff between MySQL and the vector index.
        var saved = db.sql("SELECT id FROM documents WHERE user_id = ? AND sha256 = ?")
                .params(work.owner(), work.digest()).query(Long.class).optional();
        if (saved.isPresent()) {
            var doc = documents.get(saved.get());
            return doc.status() == DocumentStatus.INDEXED ? doc : documents.reindex(doc.id());
        }
        byte[] payload = db.sql("SELECT payload FROM pdf_tasks WHERE id = ? AND token = ?")
                .params(lease.id(), lease.token()).query(byte[].class).single();
        return documents.processValidated(new ValidatedPdfFile(work.filename(), "application/pdf", payload));
    }

    private void finish(Lease lease, String state, String message) {
        db.sql("""
                UPDATE pdf_tasks SET state = ?, message = LEFT(?, 300), payload = NULL,
                    lease_until = NULL, token = NULL WHERE id = ? AND token = ?
                """).params(state, message, lease.id(), lease.token()).update();
    }
}
