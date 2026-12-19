package com.documind.drift;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.projects.ProjectService;
import com.documind.security.CurrentUserProvider;
import com.documind.sources.SourceService.Evidence;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class DriftService {
    record Binding(long id, String guideLabel, String handler) {}
    public record Check(long id, long bindingId, long revisionId, String guideLabel, String handler,
                        Long guideId, Long codeId, String outcome, String state, String reason,
                        LocalDateTime checkedAt, LocalDateTime reviewedAt, boolean retired) {}

    private final JdbcClient db;
    private final ProjectService projects;
    private final CurrentUserProvider users;

    public DriftService(JdbcClient db, ProjectService projects, CurrentUserProvider users) {
        this.db = db;
        this.projects = projects;
        this.users = users;
    }

    public List<Check> history(long project) {
        projects.get(project);
        return db.sql("""
                SELECT c.id, c.binding_id, c.revision_id, b.guide_label, b.handler, c.guide_id, c.code_id,
                    c.outcome, COALESCE(r.decision, c.state) AS state, r.reason, c.checked_at, r.reviewed_at,
                    (b.retired_at IS NOT NULL) AS retired
                FROM route_checks c JOIN route_bindings b ON b.id = c.binding_id
                LEFT JOIN route_reviews r ON r.check_id = c.id
                WHERE b.project_id = ? ORDER BY c.revision_id DESC, c.id DESC
                """).param(project).query(Check.class).list();
    }

    public void bind(long project, long revision, long guideId, long codeId) {
        lockLatest(project, revision);
        List<Evidence> routes = routes(revision);
        var guide = selected(routes, guideId, "GUIDE");
        var code = selected(routes, codeId, "CODE");
        if (active(project).stream().anyMatch(b -> b.guideLabel().equals(guide.label())
                || b.handler().equals(code.label()))) {
            throw conflict("This operation is already paired. Retire the existing pair first.");
        }
        db.sql("INSERT INTO route_bindings(project_id, guide_label, handler) VALUES (?, ?, ?)")
                .params(project, guide.label(), code.label()).update();
        long id = db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
        check(id, revision, guide, code, partial(revision));
    }

    // Called in the import transaction after the project row is locked and evidence has been saved.
    public void recheck(long project, long revision) {
        var bindings = active(project);
        if (bindings.isEmpty()) return;
        var routes = routes(revision);
        boolean partial = partial(revision);
        for (var binding : bindings) {
            check(binding.id(), revision, unique(routes, "GUIDE", binding.guideLabel()),
                    unique(routes, "CODE", binding.handler()), partial);
        }
    }

    private void check(long binding, long revision, Evidence guide, Evidence code, boolean partial) {
        var previous = db.sql("""
                SELECT COALESCE(r.decision, c.state) AS state, c.fingerprint
                FROM route_checks c LEFT JOIN route_reviews r ON r.check_id = c.id
                WHERE c.binding_id = ? AND c.state <> 'UNKNOWN' ORDER BY c.id DESC LIMIT 1
                """).param(binding).query(RouteComparator.Previous.class).optional().orElse(null);
        var result = RouteComparator.compare(guide, code, partial, previous);
        db.sql("""
                INSERT INTO route_checks(binding_id, revision_id, guide_id, code_id, outcome, state, fingerprint)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """).params(binding, revision, guide == null ? null : guide.id(), code == null ? null : code.id(),
                        result.outcome(), result.state(), result.fingerprint()).update();
    }

    public void review(long project, long revision, long checkId, String decision, String reason) {
        lockLatest(project, revision);
        if (decision == null || !Set.of("CONFIRMED", "DISMISSED").contains(decision)
                || reason == null || reason.isBlank() || reason.length() > 500) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ApiErrorCode.INVALID_REQUEST,
                    "Confirm or dismiss with a reason of 1 to 500 characters.");
        }
        String state = db.sql("""
                SELECT COALESCE(r.decision,c.state) FROM route_checks c
                JOIN route_bindings b ON b.id = c.binding_id LEFT JOIN route_reviews r ON r.check_id = c.id
                WHERE c.id = ? AND c.revision_id = ? AND b.project_id = ? AND b.retired_at IS NULL
                """).params(checkId, revision, project).query(String.class).optional().orElseThrow(DriftService::missing);
        if (!state.equals("NEEDS_REVIEW")) throw conflict("This check is no longer open. Refresh the project.");
        db.sql("INSERT INTO route_reviews(check_id, actor_id, decision, reason) VALUES (?, ?, ?, ?)")
                .params(checkId, users.currentUser().getId(), decision, reason.strip()).update();
    }

    public void retire(long project, long revision, long binding) {
        lockLatest(project, revision);
        if (db.sql("""
                UPDATE route_bindings SET retired_at = NOW(6)
                WHERE project_id = ? AND id = ? AND retired_at IS NULL
                """).params(project, binding).update() != 1) throw missing();
    }

    private void lockLatest(long project, long revision) {
        projects.get(project);
        db.sql("SELECT id FROM projects WHERE id = ? AND deleted_at IS NULL FOR UPDATE")
                .param(project).query(Long.class).optional().orElseThrow(DriftService::missing);
        long latest = db.sql("SELECT id FROM source_revisions WHERE project_id = ? ORDER BY id DESC LIMIT 1")
                .param(project).query(Long.class).optional().orElseThrow(DriftService::missing);
        if (latest != revision) throw conflict("Only the newest snapshot can be reviewed. Refresh the project.");
    }

    private boolean partial(long revision) {
        return db.sql("SELECT skipped_count FROM source_revisions WHERE id = ?")
                .param(revision).query(Integer.class).single() > 0;
    }

    private List<Binding> active(long project) {
        return db.sql("SELECT id, guide_label, handler FROM route_bindings WHERE project_id = ? AND retired_at IS NULL")
                .param(project).query(Binding.class).list();
    }

    private List<Evidence> routes(long revision) {
        return db.sql("""
                SELECT e.* FROM route_evidence e JOIN source_files f ON f.id = e.file_id WHERE f.revision_id = ?
                """).param(revision).query(Evidence.class).list();
    }

    private static Evidence selected(List<Evidence> routes, long id, String kind) {
        var entry = routes.stream().filter(e -> e.id() == id && e.kind().equals(kind)).findFirst()
                .orElseThrow(DriftService::missing);
        if (entry.issue() != null || unique(routes, kind, entry.label()) == null) {
            throw conflict("Choose a supported handler and a unique Markdown heading with one route.");
        }
        return entry;
    }

    private static Evidence unique(List<Evidence> routes, String kind, String label) {
        var found = routes.stream().filter(r -> r.kind().equals(kind) && r.label().equals(label)).limit(2).toList();
        return found.size() == 1 ? found.getFirst() : null;
    }

    private static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, ApiErrorCode.NOT_FOUND, "Review evidence not found.");
    }

    private static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, ApiErrorCode.PROJECT_CHANGED, message);
    }
}
