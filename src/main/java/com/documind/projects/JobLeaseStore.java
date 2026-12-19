package com.documind.projects;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/** Internal worker operations. Each state transition is one conditional SQL update. */
@Repository
public class JobLeaseStore {
    private final JdbcClient db;

    public JobLeaseStore(JdbcClient db) {
        this.db = db;
    }

    public Optional<UUID> claim(long jobId) {
        UUID token = UUID.randomUUID();
        int changed = db.sql("""
                UPDATE jobs j JOIN projects p ON j.project_id = p.id
                SET j.state = 'RUNNING', j.attempts = j.attempts + 1,
                    j.lease_token = ?, j.lease_until = NOW(6) + INTERVAL 2 MINUTE
                WHERE j.id = ? AND p.deleted_at IS NULL AND
                    ((j.state = 'QUEUED' AND j.available_at <= NOW(6))
                     OR (j.state = 'RUNNING' AND j.lease_until <= NOW(6)))
                """).params(token.toString(), jobId).update();
        return changed == 1 ? Optional.of(token) : Optional.empty();
    }

    public boolean complete(long jobId, UUID token) {
        return db.sql("""
                UPDATE jobs SET state = 'DONE', payload = JSON_OBJECT(), lease_until = NULL, lease_token = NULL
                WHERE id = ? AND state = 'RUNNING' AND lease_token = ? AND lease_until > NOW(6)
                """).params(jobId, token.toString()).update() == 1;
    }
}
