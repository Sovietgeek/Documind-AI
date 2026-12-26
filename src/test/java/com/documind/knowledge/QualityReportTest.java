package com.documind.knowledge;

import org.junit.jupiter.api.Test;

import java.util.*;

import static com.documind.knowledge.QualityBenchmarkTest.*;
import static org.junit.jupiter.api.Assertions.*;

class QualityReportTest {
    @Test
    void detectsWrongPageUnsupportedAnswerAndMissingPairs() {
        var outputs = new HashMap<String, KnowledgeService.Answer>();
        for (var pair : CASES) {
            outputs.put(pair.topic(), response(null));
            outputs.put(pair.question(), response(null));
        }
        ABSENT.forEach(question -> outputs.put(question, response(null)));
        var empty = QualityReport.evaluate(new Run("test", 1, 2, outputs));
        assertTrue(empty.contains("Citation accuracy | N/A"));
        assertTrue(empty.contains("Unresolved " + CASES.size()));
        assertTrue(empty.contains("TN 0"));

        // One correct quote on the wrong page, plus one answer to an unanswerable question.
        outputs.put(CASES.getFirst().question(), response(CASES.getFirst().first()));
        outputs.put(ABSENT.getFirst(), response("Invented."));
        var scored = QualityReport.evaluate(new Run("test", 1, 2, outputs));
        assertTrue(scored.contains("Citation accuracy | 0.0% (0/2)"));
        assertTrue(scored.contains("hallucination proxy) | 50.0% (1/2)"));
    }

    private KnowledgeService.Answer response(String text) {
        var claims = text == null ? List.<EvidenceAnswer.Claim>of() : List.of(new EvidenceAnswer.Claim(1, text));
        var page = new Passage("fixture", "test", "Annual leave is 20 days.", 1L, 99);
        return new KnowledgeService.Answer("test", null, List.of(1L), "test",
                text == null ? "INSUFFICIENT_EVIDENCE" : "ANSWERED", false, claims,
                List.of(new HybridSearch.Hit(page, 1, 1, 1)), List.of(), List.of(), null, 1, null,
                new PdfComparison.Result(List.of(), false));
    }
}
