package com.documind.knowledge;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class StructuredEvidenceTest {
    private static final List<Passage> CELLS = List.of(new Passage("a", "p",
            "Cell | Revenue | Third Quarter 2025 | $123 million\n"
            + "Cell | Revenue | Third Quarter 2024 | $456 million", 8L, 9));

    @Test
    void selectsTheRequestedYear() {
        var result = StructuredEvidence.find("What was revenue in the third quarter of 2024?", CELLS);
        assertTrue(result.best().quote().endsWith("$456 million"));
        assertEquals(9, result.best().page().pageNumber());
    }

    @Test
    void refusesUnknownYearsAndArithmetic() {
        assertNull(StructuredEvidence.find("Revenue in third quarter 2023?", CELLS));
        assertNull(StructuredEvidence.find("Revenue growth in third quarter 2024?", CELLS));
    }

    @Test
    void conflictingValuesRequireClarification() {
        var passages = List.of(
                new Passage("a", "p", "Cell | Sales | Full Year 2025 | $321 million", 1L, 1),
                new Passage("b", "q", "Cell | Sales | Full Year 2025 | $654 million", 2L, 1));
        assertTrue(StructuredEvidence.find("Sales in full year 2025?", passages).ambiguous());
    }

    @Test
    void startDatesMustBeAttachedToTheSubject() {
        var pages = List.of(new Passage("p", "page", "Contract term begins after delivery.", 1L, 1));
        assertNull(StructuredEvidence.find("When does the insurance begin?", pages));
        assertNotNull(StructuredEvidence.find("When does the contract term begin?", pages));
    }
}
