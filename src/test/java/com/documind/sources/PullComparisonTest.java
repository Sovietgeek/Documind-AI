package com.documind.sources;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PullComparisonTest {
    private static final String BASE = "a".repeat(40);
    private static final String HEAD = "b".repeat(40);
    private static final String MERGE = "c".repeat(40);
    private static final GitHubSnapshot.Target PR = new GitHubSnapshot.Target("team/demo", 4);
    private final JsonMapper json = JsonMapper.builder().build();
    private final List<String> calls = new ArrayList<>();

    private PullComparison fixture(int count, String files) {
        return new PullComparison(json) {
            @Override
            byte[] get(String url) throws IOException {
                calls.add(url);
                if (count < 0) throw new IOException("Offline");
                String response = url.contains("/pulls/") ? """
                        {"head":{"sha":"%s"},"base":{"sha":"%s"},"changed_files":%d,"title":"Example"}
                        """.formatted(HEAD, BASE, count) : """
                        {"merge_base_commit":{"sha":"%s"},"files":%s}
                        """.formatted(MERGE, files);
                return response.getBytes(StandardCharsets.UTF_8);
            }
        };
    }

    @Test
    void pinsComparisonAndKeepsOnlySourceMetadata() {
        var report = fixture(3, """
                [{"filename":"old.java","status":"removed","additions":0,"deletions":3,"patch":"private diff"},
                 {"filename":"notes.txt","previous_filename":"notes.md","status":"renamed","additions":1,"deletions":0},
                 {"filename":"logo.png","status":"added","additions":0,"deletions":0}]
                """).fetch(PR, HEAD);
        assertThat(calls.getLast()).endsWith("/compare/" + BASE + "..." + HEAD + "?per_page=1");
        assertThat(report.status()).isEqualTo("READY");
        assertThat(report.mergeBase()).isEqualTo(MERGE);
        assertThat(report.total()).isEqualTo(3);
        assertThat(report.files()).hasSize(2);
        assertThat(report.files().getLast().previous()).isEqualTo("notes.md");
        String stored = json.writeValueAsString(report);
        assertThat(stored).doesNotContain("patch", "logo.png");
        assertThat(json.readValue(stored, PullComparison.Report.class)).isEqualTo(report);
    }

    @Test
    void avoidsNetworkForUploadsAndBranchImports() {
        var comparison = fixture(0, "[]");
        assertThat(comparison.fetch(null, null)).isNull();
        assertThat(comparison.fetch(new GitHubSnapshot.Target("team/demo", null), HEAD)).isNull();
        assertThat(comparison.fetch(PR, null).status()).isEqualTo("MISSING_COMMIT");
        assertThat(calls).isEmpty();
    }

    @Test
    void doesNotCompareStaleOrOversizedPulls() {
        assertThat(fixture(1, "[]").fetch(PR, BASE).status()).isEqualTo("HEAD_CHANGED");
        assertThat(fixture(301, "[]").fetch(PR, HEAD).status()).isEqualTo("TOO_LARGE");
        assertThat(calls).hasSize(2).allMatch(url -> url.endsWith("/pulls/4"));
    }

    @Test
    void distinguishesEmptyIncompleteAndFailedComparisons() {
        assertThat(fixture(0, "[]").fetch(PR, HEAD).status()).isEqualTo("READY");
        assertThat(fixture(1, "[]").fetch(PR, HEAD).status()).isEqualTo("INCOMPLETE");
        assertThat(fixture(1, "bad").fetch(PR, HEAD).status()).isEqualTo("UNAVAILABLE");
        assertThat(fixture(-1, "[]").fetch(PR, HEAD).status()).isEqualTo("UNAVAILABLE");
    }
}
