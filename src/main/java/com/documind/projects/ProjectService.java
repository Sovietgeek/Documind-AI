package com.documind.projects;

import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.security.CurrentUserProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class ProjectService {
    public record Project(long id, String name, long generation) {}

    private static final String OWNED = """
            SELECT id, name, generation FROM projects
            WHERE owner_id = ? AND deleted_at IS NULL
            """;

    private final JdbcClient db;
    private final CurrentUserProvider users;

    public ProjectService(JdbcClient db, CurrentUserProvider users) {
        this.db = db;
        this.users = users;
    }

    public List<Project> list() {
        return db.sql(OWNED + " ORDER BY id DESC").param(users.currentUser().getId())
                .query(Project.class).list();
    }

    public Project get(long id) {
        return db.sql(OWNED + " AND id = ?").params(users.currentUser().getId(), id)
                .query(Project.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        ApiErrorCode.NOT_FOUND, "Project not found."));
    }

    @Transactional
    public Project create(String name) {
        db.sql("INSERT INTO projects (owner_id, name) VALUES (?, ?)")
                .params(users.currentUser().getId(), cleanName(name)).update();
        // MySQL scopes this value to the transaction's connection.
        return get(db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single());
    }

    @Transactional
    public Project rename(long id, String name, long generation) {
        int updated = db.sql("""
                UPDATE projects SET name = ?, generation = generation + 1
                WHERE owner_id = ? AND id = ? AND deleted_at IS NULL AND generation = ?
                """).params(cleanName(name), users.currentUser().getId(), id, generation).update();
        if (updated == 0) {
            get(id); // Only an owner can learn that the version changed.
            throw new ApiException(HttpStatus.CONFLICT, ApiErrorCode.PROJECT_CHANGED,
                    "Project changed. Refresh and try again.");
        }
        return get(id);
    }

    private String cleanName(String name) {
        if (name == null || name.isBlank() || name.strip().length() > 100
                || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ApiErrorCode.INVALID_REQUEST,
                    "Use a project name with 1 to 100 characters on one line.");
        }
        return name.strip();
    }
}
