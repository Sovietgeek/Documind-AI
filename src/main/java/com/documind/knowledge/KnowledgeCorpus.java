package com.documind.knowledge;

import com.documind.config.EmbeddingProperties;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.ApiException;
import com.documind.projects.ProjectService;
import com.documind.security.CurrentUserProvider;
import com.documind.sources.SourceService;
import com.documind.util.VectorCodec;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
class KnowledgeCorpus {
    record Selection(List<Passage> passages, Map<String, float[]> vectors, boolean partial) {}
    private static final int LIMIT = 160;
    private final ProjectService projects;
    private final SourceService sources;
    private final CurrentUserProvider users;
    private final JdbcClient db;
    private final EmbeddingProperties embeddings;

    KnowledgeCorpus(ProjectService projects, SourceService sources, CurrentUserProvider users,
                    JdbcClient db, EmbeddingProperties embeddings) {
        this.projects = projects;
        this.sources = sources;
        this.users = users;
        this.db = db;
        this.embeddings = embeddings;
    }

    @Transactional(readOnly = true)
    public Selection load(long project, Long revision, List<Long> documents) {
        projects.get(project);
        if (documents.size() > 6 || documents.stream().anyMatch(Objects::isNull)
                || new HashSet<>(documents).size() != documents.size()) {
            throw invalid("Select up to six distinct PDFs.");
        }
        var passages = new ArrayList<Passage>();
        var vectors = new HashMap<String, float[]>();
        boolean partial = revision != null && snapshot(project, revision, passages);
        for (long id : documents) pdf(id, passages, vectors);
        if (passages.isEmpty()) throw invalid("Choose an indexed PDF or a readable snapshot.");
        return new Selection(passages, vectors, partial);
    }

    private boolean snapshot(long project, long revision, List<Passage> output) {
        var detail = sources.detail(project, revision);
        boolean partial = false;
        for (var file : detail.files()) {
            if (file.issue() != null) {
                partial = true;
                continue;
            }
            String location = "#" + revision + " · " + file.path();
            for (var route : detail.routes()) {
                if (route.fileId() != file.id()) continue;
                if (route.issue() != null) {
                    partial = true;
                    continue;
                }
                String label = route.kind().equals("CODE") ? "Spring mapping" : "Guide";
                String fact = label + " · " + route.label() + " → " + route.verb() + " " + route.path();
                add(output, new Passage("route-" + route.id(), location + " L" + route.firstLine()
                        + "–" + route.lastLine(), fact));
            }
            String text = sources.file(project, revision, file.id()).body();
            String[] lines = text.split("\\R");
            for (int start = 0; start < lines.length;) {
                int end = start;
                StringBuilder block = new StringBuilder();
                while (end < lines.length && end - start < 24 && block.length() + lines[end].length() < 1200) {
                    block.append(lines[end++]).append('\n');
                }
                if (start == end) throw invalid("A source line exceeds the local context limit. Split long lines.");
                if (!block.toString().isBlank()) {
                    add(output, new Passage("file-" + file.id() + "-" + start,
                            location + " L" + (start + 1) + "–" + end, block.toString().strip()));
                }
                start = end;
            }
        }
        return partial;
    }

    private void pdf(long id, List<Passage> output, Map<String, float[]> vectors) {
        var chunks = db.sql("""
                SELECT c.id, d.original_filename, c.page_number, c.content, e.vector
                FROM documents d JOIN document_chunks c ON c.document_id = d.id
                LEFT JOIN document_chunk_embeddings e ON e.chunk_id = c.id
                    AND e.provider = ? AND e.model = ? AND e.dimensions = ?
                WHERE d.id = ? AND d.user_id = ? AND d.status = 'INDEXED'
                ORDER BY c.chunk_index LIMIT 161
                """).params(embeddings.provider(), embeddings.model(), embeddings.dimensions(),
                        id, users.currentUser().getId()).query((rs, row) -> {
            String key = "chunk-" + rs.getLong("id");
            byte[] bytes = rs.getBytes("vector");
            if (bytes != null) vectors.put(key, VectorCodec.fromBytes(bytes));
            // Keep structured coordinates so the reader never parses a filename or model output.
            int page = rs.getInt("page_number");
            return new Passage(key, rs.getString("original_filename") + " · PDF #" + id + " p."
                    + page, rs.getString("content"), id, page);
        }).list();
        if (chunks.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, ApiErrorCode.NOT_FOUND,
                "Selected PDF is unavailable.");
        chunks.forEach(chunk -> add(output, chunk));
    }

    private static void add(List<Passage> passages, Passage passage) {
        if (passages.size() >= LIMIT) throw invalid("Selection exceeds 160 passages. Choose a smaller snapshot or fewer PDFs.");
        passages.add(passage);
    }

    static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, ApiErrorCode.INVALID_REQUEST, message);
    }
}
