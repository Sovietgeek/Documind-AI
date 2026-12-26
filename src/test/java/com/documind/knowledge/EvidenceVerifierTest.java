package com.documind.knowledge;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class EvidenceVerifierTest {
    @Test
    void rerankingKeepsTheWinningSentenceBoundToItsSource() {
        var first = new PolicyEvidence.Candidate(new EvidenceAnswer.Claim(1, "purchase"), 5, true);
        var second = new PolicyEvidence.Candidate(new EvidenceAnswer.Claim(2, "registration"), 4, true);
        var result = EvidenceVerifier.rerank(List.of(first, second), new float[]{1, 0},
                List.of(new float[]{0, 1}, new float[]{1, 0}));
        assertEquals(second.claim(), result.getFirst().claim());
    }

    @Test
    void similarTopicsDoNotOverrideMissingValues() {
        assertFalse(EvidenceVerifier.supports("What were net sales?", "Net sales rose 3 percent."));
        assertTrue(EvidenceVerifier.supports("What were net sales?", "Net sales were $19 million."));
        assertFalse(EvidenceVerifier.supports("When must I register?", "Purchase within 90 days."));
    }

    @Test
    void datedCellsMustMatchThePeriod() {
        String cell = "Cell | Net revenue | Quarter Ended April 2, 2023 | $11 million";
        assertFalse(EvidenceVerifier.supports("Net revenue for quarter ended April 2, 2024?", cell));
        assertTrue(EvidenceVerifier.supports("Net revenue for quarter ended April 2, 2023?", cell));
    }
}
