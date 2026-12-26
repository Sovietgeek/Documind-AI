package com.documind.knowledge;

import com.documind.sources.SourceService.Evidence;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownCorrectionTest {
    private final Evidence guide = new Evidence(1, 1, "GUIDE", "Add", "GET", "/old", 2, 2, null);
    private final Evidence handler = new Evidence(2, 2, "CODE", "A.add()", "POST", "/new", 1, 3, null);

    @Test
    void editsOnlyCitedLineAndKeepsFormatting() {
        String original = "GET /old\r\n  - `GET`  `/old`  \r\nGET /old\n";
        var edit = MarkdownCorrection.create(original, guide, handler).orElseThrow();
        assertThat(edit.original()).isEqualTo("  - `GET`  `/old`  ");
        assertThat(edit.proposed()).isEqualTo("  - `POST`  `/new`  ");
        assertThat(edit.markdown()).isEqualTo("GET /old\r\n  - `POST`  `/new`  \r\nGET /old\n");
    }

    @Test
    void handlesInlineCodeOnLastLine() {
        assertThat(MarkdownCorrection.create("# Add\n* `GET /old`", guide, handler)
                .orElseThrow().markdown()).isEqualTo("# Add\n* `POST /new`");
    }

    @Test
    void declinesMissingChangedOrAmbiguousEvidence() {
        for (String text : new String[]{"GET /old", "# Add\nGET /other", "# Add\nGET /old (legacy)"}) {
            assertThat(MarkdownCorrection.create(text, guide, handler)).isEmpty();
        }
        var unsafe = new Evidence(2, 2, "CODE", "A.add()", "POST", "/new\n# injected", 1, 3, null);
        assertThat(MarkdownCorrection.create("# Add\nGET /old", guide, unsafe)).isEmpty();
    }

    @Test
    void checksBothRoutesAndRejectsAdditionalRoutes() {
        String valid = "The guide lists GET /v1. Direct callers use GET /v1/users.";
        assertThat(DriftDrafts.supported(valid, "GET /v1", "GET /v1/users")).isTrue();
        for (String text : new String[]{"", "GET /v1/users", valid + " Or DELETE /admin.",
                "GET /v1 and GET /v1/users.json", "GET /v1 and GET /v1/users/extra"}) {
            assertThat(DriftDrafts.supported(text, "GET /v1", "GET /v1/users")).isFalse();
        }
    }
}
