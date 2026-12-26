package com.documind.knowledge;

import com.documind.exception.DuplicateDocumentException;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.projects.ProjectService;
import com.documind.security.CurrentUserProvider;
import com.documind.service.DocumentService;
import com.documind.service.PdfUploadValidator;
import com.documind.util.Hashing;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@Profile("!demo")
@RequestMapping("/api/v1/projects/{project}/pdf-tasks")
public class PdfTaskController {
    record Task(String id, String filename, Long previousId, Long documentId, String state,
                String message, boolean seen) {}

    private final ProjectService projects;
    private final DocumentService documents;
    private final PdfUploadValidator validator;
    private final CurrentUserProvider users;
    private final JdbcClient db;

    PdfTaskController(ProjectService projects, DocumentService documents, PdfUploadValidator validator,
                      CurrentUserProvider users, JdbcClient db) {
        this.projects = projects;
        this.documents = documents;
        this.validator = validator;
        this.users = users;
        this.db = db;
    }

    // Lock the owner row before counting. Two browser tabs cannot both take the last slot.
    private void reserveCapacity(long owner) {
        db.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(owner).query(Long.class).single();
        long active = db.sql("""
                SELECT COUNT(*) FROM pdf_tasks t JOIN projects p ON p.id = t.project_id
                WHERE p.owner_id = ? AND t.state NOT IN ('DONE','FAILED')
                """).param(owner).query(Long.class).single();
        if (active >= 5) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, ApiErrorCode.UPLOAD_QUEUE_FULL,
                    "Five PDFs are already queued or processing. Wait for one to finish.");
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Task submit(@PathVariable long project, @RequestPart("file") MultipartFile file,
                       @RequestParam(required = false) Long previousId) {
        projects.get(project);
        if (previousId != null) documents.get(previousId);
        var pdf = validator.validate(file);
        String digest = Hashing.sha256Hex(pdf.bytes());
        long owner = users.currentUser().getId();
        reserveCapacity(owner);
        if (db.sql("""
                SELECT COUNT(*) FROM pdf_tasks t JOIN projects p ON p.id = t.project_id
                WHERE p.owner_id = ? AND t.digest = ? AND t.state NOT IN ('DONE','FAILED')
                """).params(owner, digest).query(Long.class).single() > 0
                || db.sql("SELECT COUNT(*) FROM documents WHERE user_id = ? AND sha256 = ?")
                .params(owner, digest).query(Long.class).single() > 0) throw new DuplicateDocumentException();

        String id = UUID.randomUUID().toString();
        db.sql("""
                INSERT INTO pdf_tasks(id, project_id, filename, digest, payload, previous_id, state)
                VALUES (?, ?, ?, ?, ?, ?, 'QUEUED')
                """).params(id, project, pdf.filename(), digest, pdf.bytes(), previousId).update();
        return new Task(id, pdf.filename(), previousId, null, "QUEUED", "", false);
    }

    @GetMapping
    public List<Task> inbox(@PathVariable long project) {
        projects.get(project);
        return db.sql("""
                SELECT id, filename, previous_id, document_id, state, message, seen FROM pdf_tasks
                WHERE project_id = ? ORDER BY seen, created_at DESC LIMIT 50
                """).param(project).query(Task.class).list();
    }

    // Reuse stored PDF bytes/vectors. Only failed tasks with a persisted document can be retried.
    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void retry(@PathVariable long project, @PathVariable UUID id) {
        projects.get(project);
        reserveCapacity(users.currentUser().getId());
        int queued = db.sql("""
                UPDATE pdf_tasks SET state = 'QUEUED', seen = FALSE, message = ''
                WHERE project_id = ? AND id = ? AND state = 'FAILED' AND document_id IS NOT NULL
                """).params(project, id.toString()).update();
        if (queued == 0) throw KnowledgeCorpus.invalid("This task cannot be retried.");
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable long project, @PathVariable UUID id) {
        projects.get(project);
        db.sql("""
                UPDATE pdf_tasks SET seen = TRUE WHERE project_id = ? AND id = ?
                AND state IN ('DONE','FAILED')
                """).params(project, id.toString()).update();
    }
}
