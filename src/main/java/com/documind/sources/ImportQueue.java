package com.documind.sources;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.projects.JobLeaseStore;
import com.documind.projects.ProjectService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

@Service
public class ImportQueue {
    record Payload(String release, List<SnapshotReader.Input> files) {}
    record Status(long id, String state, int attempts, Long resultRevision, String errorCode) {}

    private final ProjectService projects;
    private final SourceService sources;
    private final SnapshotReader reader;
    private final GitHubSnapshot github;
    private final PullComparison comparison;
    private final JdbcClient db;
    private final JobLeaseStore leases;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;

    ImportQueue(ProjectService projects, SourceService sources, SnapshotReader reader, JdbcClient db,
                JobLeaseStore leases, ObjectMapper json, PlatformTransactionManager manager,
                GitHubSnapshot github, PullComparison comparison) {
        this.comparison = comparison;
        this.github = github;
        this.projects = projects;
        this.sources = sources;
        this.reader = reader;
        this.db = db;
        this.leases = leases;
        this.json = json;
        this.transaction = new TransactionTemplate(manager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    Status enqueue(long project, String release, List<MultipartFile> files) {
        projects.get(project);
        if (release.isBlank() || release.length() > 80 || release.codePoints().anyMatch(Character::isISOControl)) {
            throw SnapshotReader.invalid("Enter a release label of 1 to 80 characters.");
        }
        return submit(project, new Payload(release.strip(), reader.capture(files)), null, null);
    }

    Status enqueueGitHub(long project, String repository) {
        projects.get(project);
        var target = GitHubSnapshot.target(repository);
        var snapshot = github.fetch(target);
        return submit(project, new Payload(snapshot.release(), snapshot.files()), target, snapshot.commit());
    }

    private Status submit(long project, Payload input, GitHubSnapshot.Target target, String commit) {
        String payload = json.writeValueAsString(input);
        var report = comparison.fetch(target, commit);
        return transaction.execute(tx -> {
            lock(project);
            int pending = db.sql("""
                    SELECT COUNT(*) FROM jobs WHERE project_id = ? AND state IN ('QUEUED','RUNNING')
                    """).param(project).query(Integer.class).single();
            if (pending > 0) throw new ApiException(HttpStatus.CONFLICT, ApiErrorCode.PROJECT_CHANGED,
                    "An import is already pending for this project.");
            db.sql("""
                    INSERT INTO jobs(project_id,kind,dedupe_key,payload,github_repository,pull_number,commit_sha,pull_comparison)
                    VALUES (?,'SNAPSHOT',?,?,?,?,?,?)
                    """).params(project, UUID.randomUUID().toString(), payload,
                    target == null ? null : target.repository(), target == null ? null : target.number(),
                    commit, report == null ? null : json.writeValueAsString(report)).update();
            return latest(project);
        });
    }

    Status latest(long project) {
        projects.get(project);
        return db.sql("""
                SELECT id,state,attempts,result_revision,error_code FROM jobs
                WHERE project_id = ? AND kind = 'SNAPSHOT' ORDER BY id DESC LIMIT 1
                """).param(project).query(Status.class).optional().orElse(new Status(0,"IDLE",0,null,null));
    }

    private void lock(long project) {
        db.sql("SELECT id FROM projects WHERE id = ? AND deleted_at IS NULL FOR UPDATE")
                .param(project).query(Long.class).optional().orElseThrow(() ->
                        new ApiException(HttpStatus.NOT_FOUND, ApiErrorCode.NOT_FOUND, "Project unavailable."));
    }

    @Scheduled(fixedDelayString = "${documind.worker.delay-ms:1500}")
    public void tick() {
        var next = db.sql("""
                SELECT id FROM jobs WHERE kind = 'SNAPSHOT' AND
                ((state='QUEUED' AND available_at <= NOW(6)) OR (state='RUNNING' AND lease_until <= NOW(6)))
                ORDER BY id LIMIT 1
                """).query(Long.class).optional();
        next.ifPresent(id -> leases.claim(id).ifPresent(token -> process(id, token)));
    }

    private void process(long id, UUID token) {
        try {
            long project = db.sql("SELECT project_id FROM jobs WHERE id = ?").param(id).query(Long.class).single();
            String raw = db.sql("SELECT payload FROM jobs WHERE id = ? AND lease_token = ?")
                    .params(id, token.toString()).query(String.class).single();
            Payload payload = json.readValue(raw, Payload.class);
            var snapshot = reader.parseInputs(payload.files());
            transaction.executeWithoutResult(tx -> {
                lock(project);
                // This update and all evidence writes commit together or roll back together.
                if (!leases.complete(id, token)) return;
                long revision = sources.persist(project, payload.release(), snapshot);
                db.sql("UPDATE jobs SET result_revision = ?, error_code = NULL WHERE id = ?")
                        .params(revision, id).update();
            });
        } catch (RuntimeException failure) {
            boolean rejected = failure instanceof ApiException api && api.getStatus().is4xxClientError();
            String reason = rejected ? failure.getMessage() : "Temporary import failure";
            db.sql("""
                    UPDATE jobs SET state = IF(attempts >= 4 OR ?, 'FAILED', 'QUEUED'),
                    error_code = ?, lease_token = NULL, lease_until = NULL,
                    payload = IF(state='FAILED', JSON_OBJECT(), payload),
                    available_at = TIMESTAMPADD(SECOND, CASE attempts WHEN 1 THEN 5 WHEN 2 THEN 30 ELSE 120 END, NOW(6))
                    WHERE id = ? AND lease_token = ?
                    """).params(rejected, reason.substring(0, Math.min(64, reason.length())), id, token.toString()).update();
        }
    }
}
