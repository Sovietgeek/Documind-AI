package com.documind.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FormEvidenceTest {
    private FormEvidence.Result find(String question, String text) {
        return FormEvidence.find(question, List.of(new Passage("p", "source", text, 1L, 7)), List.of());
    }

    @Test
    void preservesSpanishUnitsForEnglishCountQuestions() {
        assertNotNull(find("How many weeks of military leave?",
                "Licencia militar de hasta 12 semanas.").best());
    }

    @Test
    void percentageRequiresARealPercentageAndTheRequestedLine() {
        String page = "Discounts apply if: 1. Multiply line 5 by 7%. Multiply line 50 by 18%.";
        assertEquals("Multiply line 5 by 7%.", find("What percentage applies to line 5?", page).best().quote());
        assertNull(find("What percentage applies to line 6?", page).best());
        assertNull(find("What percentage of discounts apply?", "Discounts apply if: 1.").best());
    }

    @Test
    void generalRuleOutranksSpecialCoverageAndUnrelatedNumbers() {
        var result = find("How many hours are generally required for coverage?",
                "Coverage requires at least 900 hours. Special coverage requires 60% and 300 hours.");
        assertTrue(result.best().quote().contains("900 hours"));
        assertNull(find("How many employees qualify?", "Employees qualify within 30 miles.").best());
    }

    @Test
    void preservesRoutingEvidenceEvenOutsideTheRetrievalWindow() {
        var result = find("Who should receive Form A-8?", "Give Form A-8 to the registrar. Do not send it to the agency.");
        assertEquals(7, result.best().page().pageNumber());
        assertEquals("Give Form A-8 to the registrar.", result.best().quote());
        assertNull(find("Who should receive Form A-9?", "Give Form A-8 to the registrar.").best());
    }

    @Test
    void asksForScopeWhenTwoFilesHaveConflictingRates() {
        var pages = List.of(new Passage("a", "a", "Payroll withholding rate is 6%.", 1L, 1),
                new Passage("b", "b", "Payroll withholding rate is 8%.", 2L, 5));
        assertTrue(FormEvidence.find("What is the payroll withholding rate?", pages, List.of()).ambiguous());
    }

    @Test
    void phoneNumbersNeedBothTopicAndNumber() {
        var result = find("What is the support hotline number?", "Sales: 800-555-0111. Support: 800-555-0145.");
        assertEquals("Support: 800-555-0145.", result.best().quote());
    }
}
