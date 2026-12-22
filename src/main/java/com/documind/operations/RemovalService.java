package com.documind.operations;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.security.CurrentUserProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RemovalService {
    private final JdbcClient db;
    private final CurrentUserProvider users;

    RemovalService(JdbcClient db, CurrentUserProvider users) {
        this.db = db;
        this.users = users;
    }

    public void project(long id, long generation) {
        long current = db.sql("""
                SELECT generation FROM projects WHERE id = ? AND owner_id = ? FOR UPDATE
                """).params(id, users.currentUser().getId()).query(Long.class).optional()
                .orElseThrow(RemovalService::missing);
        if (current != generation) {
            throw new ApiException(HttpStatus.CONFLICT, ApiErrorCode.PROJECT_CHANGED,
                    "Project changed. Refresh before removing it.");
        }
        db.sql("DELETE FROM jobs WHERE project_id = ?").param(id).update();
        db.sql("DELETE FROM project_answers WHERE project_id = ?").param(id).update();
        db.sql("""
                DELETE r FROM route_reviews r JOIN route_checks c ON c.id = r.check_id
                JOIN route_bindings b ON b.id = c.binding_id WHERE b.project_id = ?
                """).param(id).update();
        db.sql("""
                DELETE c FROM route_checks c JOIN route_bindings b ON b.id = c.binding_id WHERE b.project_id = ?
                """).param(id).update();
        db.sql("DELETE FROM route_bindings WHERE project_id = ?").param(id).update();
        db.sql("DELETE FROM source_revisions WHERE project_id = ?").param(id).update();
        db.sql("DELETE FROM projects WHERE id = ?").param(id).update();
    }

    public void document(long id) {
        long owner = users.currentUser().getId();
        var row = db.sql("""
                SELECT storage_key, status FROM documents WHERE id = ? AND user_id = ? FOR UPDATE
                """).params(id, owner).query(Stored.class).optional().orElseThrow(RemovalService::missing);
        if (!row.status().equals("INDEXED") && !row.status().equals("FAILED")) {
            throw new ApiException(HttpStatus.CONFLICT, ApiErrorCode.INVALID_REQUEST,
                    "Wait for indexing to finish before removing this document.");
        }
        db.sql("INSERT INTO pdf_cleanup(document_id, owner_id, storage_key) VALUES (?, ?, ?)")
                .params(id, owner, row.storageKey()).update();
        db.sql("""
                DELETE a FROM project_answers a JOIN projects p ON a.project_id = p.id
                WHERE p.owner_id = ? AND JSON_CONTAINS(a.document_ids, CAST(? AS JSON))
                """).params(owner, Long.toString(id)).update();
        // A historical report can still cite this PDF even after a later version replaced it.
        db.sql("""
                DELETE r FROM answer_rechecks r JOIN projects p ON r.project_id = p.id
                WHERE p.owner_id = ? AND (JSON_CONTAINS(r.before_json, CAST(? AS JSON), '$.documents')
                    OR JSON_CONTAINS(r.after_json, CAST(? AS JSON), '$.documents'))
                """).params(owner, Long.toString(id), Long.toString(id)).update();
        db.sql("DELETE FROM conversations WHERE document_id = ? AND user_id = ?").params(id, owner).update();
        db.sql("DELETE FROM documents WHERE id = ? AND user_id = ?").params(id, owner).update();
    }

    private record Stored(String storageKey, String status) {}

    private static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, ApiErrorCode.NOT_FOUND, "Item unavailable.");
    }
}
