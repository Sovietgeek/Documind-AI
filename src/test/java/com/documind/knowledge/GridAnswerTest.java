package com.documind.knowledge;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GridAnswerTest {
    private FormEvidence.Match answer(String question, String cells) {
        var p = new Passage("p", "a", "Grid | Production | " + cells, 8L, 2);
        var result = GridAnswer.find(question, List.of(p));
        return result == null ? null : result.best();
    }

    @Test
    void computesFromNamedColumnsWithoutChangingEvidence() {
        String row = "2024 = 123.45 million ; 2023 = 100 million";
        var answer = answer("Percentage change in production from 2023 to 2024?", row);
        assertTrue(answer.calculation().endsWith("23.45%"));
        assertTrue(answer.quote().endsWith(row));
        assertEquals(2, answer.page().pageNumber());
        assertTrue(answer("Average production in 2023 and 2024?", row).calculation().endsWith("111.725 million"));
        assertTrue(answer("Production difference between 2024 and 2023?", row).calculation().endsWith("23.45 million"));
    }

    @Test
    void avoidsUnusableOperands() {
        String q = "Percentage change in production from 2023 to 2024?";
        assertNull(answer(q, "2023 = 0 ; 2024 = 3"));
        assertNull(answer(q, "2023 = 100 ; 2024 = 3%"));
        assertNull(answer(q, "2023 = 100 ; 2022 = 3"));
        assertNull(answer(q, "2023 = $100 ; 2024 = £3"));
    }
}
