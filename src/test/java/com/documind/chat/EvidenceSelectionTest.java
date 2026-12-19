package com.documind.chat;

import com.documind.dto.RetrievedChunkResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EvidenceSelectionTest {
    private static final String QUESTION = "Where is the extracted page text stored?";
    private static final String EVIDENCE = "Text is extracted page by page and stored in MySQL.";
    private final EvidenceSelection selection = EvidenceSelection.from(QUESTION, List.of(
            chunk(1, 3, "Page numbers are preserved as 1-based values."),
            chunk(2, 2, "Uploads are validated. " + EVIDENCE)));

    @Test
    void mapsSentenceNumberBackToSourceRank() {
        assertThat(selection.answer("3")).isEqualTo(EVIDENCE + " [2]");
    }

    @Test
    void rejectsUnrelatedPageInventedTextAndUnknownIds() {
        for (String reply : List.of("1", "4", "Stored in the source object [1]", "99999999999")) {
            assertThat(selection.answer(reply)).isEmpty();
        }
        assertThat(selection.answer("0")).isEqualTo(RagPromptBuilder.NO_ANSWER_SENTINEL);
    }

    private RetrievedChunkResponse chunk(int rank, int page, String content) {
        return new RetrievedChunkResponse(rank, "point", 1L, (long) rank, 0, page,
                "sample.pdf", content, 0.7, 0.3, 10, "hash", "test");
    }
}
