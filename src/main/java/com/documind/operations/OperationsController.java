package com.documind.operations;

import com.documind.security.CurrentUserProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!demo")
@RequestMapping("/api/v1")
public class OperationsController {
    private final RemovalService removals;
    private final CurrentUserProvider users;
    private final JdbcClient db;

    OperationsController(RemovalService removals, CurrentUserProvider users, JdbcClient db) {
        this.removals = removals;
        this.users = users;
        this.db = db;
    }

    record Removed(boolean removed) {}
    record Summary(long projects, long documents, long pending, long cleanup, long retrying, long questions) {}

    @PostMapping("/projects/{project}/remove")
    Removed removeProject(@PathVariable long project, @RequestParam long generation) {
        removals.project(project, generation);
        return new Removed(true);
    }

    @PostMapping("/documents/{document}/remove")
    Removed removeDocument(@PathVariable long document) {
        removals.document(document);
        return new Removed(true);
    }

    @GetMapping("/operations")
    Summary summary() {
        long owner = users.currentUser().getId();
        return db.sql("""
                SELECT
                (SELECT COUNT(*) FROM projects WHERE owner_id = :owner) AS projects,
                (SELECT COUNT(*) FROM documents WHERE user_id = :owner) AS documents,
                (SELECT COUNT(*) FROM jobs j JOIN projects p ON p.id = j.project_id
                    WHERE p.owner_id = :owner AND j.state IN ('QUEUED','RUNNING')) AS pending,
                (SELECT COUNT(*) FROM pdf_cleanup WHERE owner_id = :owner) AS cleanup,
                (SELECT COUNT(*) FROM pdf_cleanup WHERE owner_id = :owner AND attempts > 0) AS retrying,
                (SELECT COUNT(*) FROM project_answers a JOIN projects p ON p.id = a.project_id
                    WHERE p.owner_id = :owner) AS questions
                """).param("owner", owner).query(Summary.class).single();
    }
}
