package com.documind.knowledge;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PdfVersionsTest {
    private KnowledgeService.Answer answer(String text, int citation) {
        var claims = text.isEmpty() ? List.<EvidenceAnswer.Claim>of()
                : List.of(new EvidenceAnswer.Claim(citation, text));
        return new KnowledgeService.Answer("What is the allowance?", null, List.of(1L), "test",
                claims.isEmpty() ? "SEARCH_ONLY" : "ANSWERED", false, claims, List.of(), List.of(),
                List.of(), null, 1, null, null);
    }

    @Test
    void distinguishesChangedTextFromReorderedCitationsAndAbstentions() {
        var old = answer("Annual leave is 20 days.", 1);
        assertEquals("UNCHANGED", PdfVersions.verdict(old, answer("Annual leave is 20 days.", 3)));
        assertEquals("CHANGED", PdfVersions.verdict(old, answer("Annual leave is 25 days.", 1)));
        assertEquals("REVIEW", PdfVersions.verdict(old, answer("", 0)));
        assertEquals("NEW_EVIDENCE", PdfVersions.verdict(answer("", 0), old));
    }
}
