package com.documind.sources;

import com.documind.drift.DriftService;
import org.springframework.transaction.annotation.Isolation;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.projects.ProjectService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional(readOnly = true)
public class SourceService {
    public record Revision(long id, String releaseLabel, String digest, int fileCount, int skippedCount) {}
    public record Source(long id, String path, String issue) {}
    public record Evidence(long id, long fileId, String kind, String label, String verb, String path,
                           int firstLine, int lastLine, String issue) {}
    public record Origin(String repository, Integer pullNumber, String commitSha, PullComparison.Report comparison) {}
    public record Detail(List<Source> files, List<Evidence> routes, List<Origin> origins) {}
    public record Contents(String path, String body) {}

    private final ProjectService projects;
    private final JdbcClient db;

    private final DriftService drift;

    private final ObjectMapper json;

    public SourceService(ProjectService projects, JdbcClient db, DriftService drift, ObjectMapper json) {
        this.json = json;
        this.drift = drift;
        this.projects = projects;
        this.db = db;
    }

    public List<Revision> list(long project) {
        projects.get(project);
        return db.sql("""
                SELECT id, release_label, digest, file_count, skipped_count
                FROM source_revisions WHERE project_id = ? ORDER BY id DESC
                """).param(project).query(Revision.class).list();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long save(long project, String release, SnapshotReader.Snapshot snapshot) {
        projects.get(project);
        return persist(project, release, snapshot);
    }

    // Invoked by the worker only inside a transaction holding a verified job lease.
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY, readOnly = false)
    long persist(long project, String release, SnapshotReader.Snapshot snapshot) {
        // Serialize duplicate submissions for this project only. Parsing finishes before locking.
        db.sql("SELECT id FROM projects WHERE id = ? AND deleted_at IS NULL FOR UPDATE")
                .param(project).query(Long.class).optional().orElseThrow(SourceService::missing);
        var existing = db.sql("SELECT id FROM source_revisions WHERE project_id = ? AND digest = ? FOR UPDATE")
                .params(project, snapshot.digest()).query(Long.class).optional();
        if (existing.isPresent()) return existing.get();

        long skipped = snapshot.files().stream().filter(file -> file.issue() != null).count();
        db.sql("""
                INSERT INTO source_revisions(project_id, digest, release_label, file_count, skipped_count)
                VALUES (?, ?, ?, ?, ?)
                """).params(project, snapshot.digest(), release, snapshot.files().size(), skipped).update();
        long revision = insertedId();
        for (var file : snapshot.files()) {
            db.sql("INSERT INTO source_files(revision_id, path, body, issue) VALUES (?, ?, ?, ?)")
                    .params(revision, file.path(), file.body(), file.issue()).update();
            long fileId = insertedId();
            for (var route : file.routes()) {
                db.sql("""
                        INSERT INTO route_evidence(file_id, kind, label, verb, path, first_line, last_line, issue)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """).params(fileId, route.kind(), route.label(), route.verb(), route.path(),
                        route.firstLine(), route.lastLine(), route.issue()).update();
            }
        }
        drift.recheck(project, revision);
        return revision;
    }

    private long insertedId() {
        return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
    }

    public Detail detail(long project, long revision) {
        projects.get(project);
        var files = db.sql("""
                SELECT f.id, f.path, f.issue FROM source_files f
                JOIN source_revisions r ON r.id = f.revision_id
                WHERE r.project_id = ? AND r.id = ? ORDER BY f.id
                """).params(project, revision).query(Source.class).list();
        if (files.isEmpty()) throw missing();
        var routes = db.sql("""
                SELECT e.* FROM route_evidence e JOIN source_files f ON f.id = e.file_id
                WHERE f.revision_id = ? ORDER BY e.id
                """).param(revision).query(Evidence.class).list();
        // Different PRs can share an identical Java/Markdown snapshot.
        var origins = db.sql("""
                SELECT github_repository, pull_number, commit_sha, pull_comparison FROM jobs
                WHERE id IN (
                    SELECT MAX(id) FROM jobs
                    WHERE project_id = ? AND result_revision = ? AND state = 'DONE' AND github_repository IS NOT NULL
                    GROUP BY github_repository, pull_number, commit_sha
                ) ORDER BY id DESC LIMIT 10
                """).params(project, revision).query((rs, index) -> {
                    String report = rs.getString("pull_comparison");
                    return new Origin(rs.getString("github_repository"), rs.getObject("pull_number", Integer.class),
                            rs.getString("commit_sha"), report == null ? null : json.readValue(report, PullComparison.Report.class));
                }).list();
        return new Detail(files, routes, origins);
    }

    public Contents file(long project, long revision, long file) {
        projects.get(project);
        return db.sql("""
                SELECT f.path, f.body FROM source_files f JOIN source_revisions r ON r.id = f.revision_id
                WHERE r.project_id = ? AND r.id = ? AND f.id = ?
                """).params(project, revision, file).query(Contents.class).optional()
                .orElseThrow(SourceService::missing);
    }

    private static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, ApiErrorCode.NOT_FOUND, "Source not found.");
    }
}
