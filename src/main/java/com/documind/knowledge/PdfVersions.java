package com.documind.knowledge;

import com.documind.entity.DocumentStatus;
import com.documind.projects.ProjectService;
import com.documind.service.DocumentService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

import static com.documind.knowledge.KnowledgeService.Answer;

@Service
class PdfVersions {
    record Update(long previousId, long currentId) {}
    record Review(String verdict, Answer before, Answer after) {}
    private record Saved(long id, String json) {}

    private final JdbcClient db;
    private final ObjectMapper json;
    private final ProjectService projects;
    private final DocumentService documents;
    private final KnowledgeService knowledge;
    private final TransactionTemplate writes;

    PdfVersions(JdbcClient db, ObjectMapper json, ProjectService projects, DocumentService documents,
                KnowledgeService knowledge, PlatformTransactionManager manager) {
        this.db = db;
        this.json = json;
        this.projects = projects;
        this.documents = documents;
        this.knowledge = knowledge;
        this.writes = new TransactionTemplate(manager);
    }

    List<Update> list(long project) {
        projects.get(project);
        return db.sql("SELECT previous_id, current_id FROM pdf_versions WHERE project_id = ? ORDER BY created_at DESC")
                .param(project).query((rs, i) -> new Update(rs.getLong(1), rs.getLong(2))).list();
    }

    List<Review> report(long project, long current) {
        projects.get(project);
        return db.sql("""
                SELECT verdict, before_json, after_json FROM answer_rechecks
                WHERE project_id = ? AND current_id = ? ORDER BY answer_id DESC
                """).params(project, current).query((rs, i) -> new Review(rs.getString(1),
                json.readValue(rs.getString(2), Answer.class), json.readValue(rs.getString(3), Answer.class))).list();
    }

    List<Review> publish(long project, Update update) {
        projects.get(project);
        long previous = update.previousId();
        long current = update.currentId();
        // DocumentService enforces account ownership independently of project access.
        var oldFile = documents.get(previous);
        var newFile = documents.get(current);
        if (oldFile.status() != DocumentStatus.INDEXED || newFile.status() != DocumentStatus.INDEXED
                || oldFile.sha256().equals(newFile.sha256())) {
            throw KnowledgeCorpus.invalid("Choose a different indexed PDF.");
        }
        checkChain(project, update);
        var saved = affected(project, previous);
        var reviews = new ArrayList<Review>();

        // Recheck even uncited selected files. A new page can answer a previously unanswered question.
        // Perform model calls outside the transaction to avoid holding locks during inference.
        for (var row : saved) {
            var before = json.readValue(row.json(), Answer.class);
            var scope = before.documents().stream().map(id -> id == previous ? current : id).toList();
            var after = knowledge.recheck(project, before, scope);
            reviews.add(new Review(verdict(before, after), before, after));
        }

        writes.executeWithoutResult(tx -> {
            // Serialize publication with answer inserts and reject stale work from concurrent tabs.
            db.sql("SELECT id FROM projects WHERE id = ? FOR UPDATE").param(project).query(Long.class)
                    .optional().orElseThrow(ConversationMemory::changed);
            checkChain(project, update);
            if (!saved.equals(affected(project, previous))) throw ConversationMemory.changed();
            db.sql("INSERT INTO pdf_versions(project_id, previous_id, current_id) VALUES (?, ?, ?)")
                    .params(project, previous, current).update();
            for (int i = 0; i < saved.size(); i++) {
                store(project, current, saved.get(i), reviews.get(i));
            }
        });
        return reviews;
    }

    private void checkChain(long project, Update update) {
        // A successor must be a fresh upload, never an ancestor or another chain's current version.
        if (db.sql("""
                SELECT COUNT(*) FROM pdf_versions WHERE project_id = ?
                AND (previous_id IN (?, ?) OR current_id = ?)
                """).params(project, update.previousId(), update.currentId(), update.currentId())
                .query(Long.class).single() > 0 || !affected(project, update.currentId()).isEmpty()) {
            throw KnowledgeCorpus.invalid("Refresh and choose a new, unused PDF as the next version.");
        }
    }

    private List<Saved> affected(long project, long document) {
        return db.sql("""
                SELECT id, response_json FROM project_answers WHERE project_id = ? AND revision_id IS NULL
                AND JSON_CONTAINS(document_ids, CAST(? AS JSON)) ORDER BY id DESC
                """).params(project, Long.toString(document))
                .query((rs, i) -> new Saved(rs.getLong(1), rs.getString(2))).list();
    }

    private void store(long project, long current, Saved saved, Review review) {
        String after = json.writeValueAsString(review.after());
        db.sql("""
                INSERT INTO answer_rechecks(project_id, current_id, answer_id, verdict, before_json, after_json)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(project, current, saved.id(), review.verdict(), saved.json(), after).update();
        // Preserve the thread cursor and question. Future follow-ups see only the new evidence.
        db.sql("UPDATE project_answers SET document_ids = ?, response_json = ? WHERE project_id = ? AND id = ?")
                .params(json.writeValueAsString(review.after().documents()), after, project, saved.id()).update();
    }

    static String verdict(Answer before, Answer after) {
        if (after.comparison() != null) {
            if (after.comparison().rows().isEmpty()) return "REVIEW";
            return comparisonText(before).equals(comparisonText(after)) ? "UNCHANGED" : "CHANGED";
        }
        if (!"ANSWERED".equals(after.outcome())) return "REVIEW";
        if (!"ANSWERED".equals(before.outcome())) return "NEW_EVIDENCE";
        // A shifted page or ranking alone does not change the quoted answer.
        var oldText = before.claims().stream().map(EvidenceAnswer.Claim::text).sorted().toList();
        var newText = after.claims().stream().map(EvidenceAnswer.Claim::text).sorted().toList();
        return oldText.equals(newText) ? "UNCHANGED" : "CHANGED";
    }

    private static List<String> comparisonText(Answer answer) {
        return answer.comparison().rows().stream().map(row -> row.kind() + row.quotes().stream()
                .map(q -> answer.documents().indexOf(q.documentId()) + ":" + q.text()).sorted().toList())
                .sorted().toList();
    }
}
