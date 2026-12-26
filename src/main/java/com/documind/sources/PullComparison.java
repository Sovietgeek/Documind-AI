package com.documind.sources;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.net.URI;
import java.util.List;

@Component
class PullComparison {
    record Report(String status, String base, String mergeBase, int total, List<Change> files) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Change(String filename, @JsonProperty("previous_filename") String previous,
                  String status, int additions, int deletions) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Commit(String sha) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Pull(Commit base, Commit head, @JsonProperty("changed_files") Integer total) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Comparison(@JsonProperty("merge_base_commit") Commit mergeBase, List<Change> files) {}

    private final ObjectMapper json;

    PullComparison(ObjectMapper json) {
        this.json = json;
    }

    Report fetch(GitHubSnapshot.Target target, String head) {
        if (target == null || target.number() == null) return null;
        if (head == null) return unavailable("MISSING_COMMIT");
        String root = "https://api.github.com/repos/" + target.repository();
        try {
            var pull = json.readValue(get(root + "/pulls/" + target.number()), Pull.class);
            if (pull == null || !valid(pull.base()) || !valid(pull.head()) || pull.total() == null) {
                return unavailable("INCOMPLETE");
            }
            if (!head.equals(pull.head().sha())) return unavailable("HEAD_CHANGED");
            if (pull.total() > 300) return unavailable("TOO_LARGE");
            // Pin both ends. A later push cannot change this comparison.
            var diff = json.readValue(get(root + "/compare/" + pull.base().sha() + "..." + head
                    + "?per_page=1"), Comparison.class);
            return summarize(pull, diff);
        } catch (IOException | JacksonException error) {
            return unavailable("UNAVAILABLE");
        }
    }

    static Report summarize(Pull pull, Comparison diff) {
        if (diff == null || !valid(diff.mergeBase()) || diff.files() == null
                || diff.files().size() != pull.total()
                || diff.files().stream().anyMatch(file -> file == null || file.filename() == null
                || file.status() == null || file.additions() < 0 || file.deletions() < 0)) {
            return unavailable("INCOMPLETE");
        }
        var sources = diff.files().stream().filter(f -> source(f.filename()) || source(f.previous())).toList();
        return new Report("READY", pull.base().sha(), diff.mergeBase().sha(), pull.total(), sources);
    }

    private static boolean source(String name) {
        return name != null && (name.endsWith(".java") || name.endsWith(".md"));
    }

    private static boolean valid(Commit commit) {
        return commit != null && commit.sha() != null && commit.sha().matches("[a-f0-9]{40}");
    }

    private static Report unavailable(String status) {
        return new Report(status, null, null, 0, List.of());
    }

    byte[] get(String url) throws IOException {
        var connection = (HttpsURLConnection) URI.create(url).toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(6000);
        connection.setRequestProperty("User-Agent", "DocuMind");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("GitHub comparison unavailable");
            try (var stream = connection.getInputStream()) {
                int limit = 4 * SnapshotReader.MIB;
                byte[] data = stream.readNBytes(limit + 1);
                if (data.length > limit) throw new IOException("Comparison exceeds limit");
                return data;
            }
        } finally {
            connection.disconnect();
        }
    }
}
