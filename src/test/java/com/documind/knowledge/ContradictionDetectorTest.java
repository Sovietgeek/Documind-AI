package com.documind.knowledge;

import com.documind.knowledge.PdfComparison.Quote;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContradictionDetectorTest {
    private PdfComparison.Row compare(String left, String right, String suggestion) {
        var quotes = List.of(new Quote(10, 2, left), new Quote(20, 7, right));
        return PdfComparison.align(quotes, suggestion).rows().getFirst();
    }

    @ParameterizedTest
    @CsvSource({
            "Annual leave is 20 days.,Annual leave is 25 days.,FIXED_AMOUNT",
            "The upload quota is 4 gigabytes.,The upload quota is 8 GB.,FIXED_AMOUNT",
            "The notice period lasts 2 weeks.,Staff must provide 3 weeks of notice.,FIXED_AMOUNT",
            "The fee is $100.,The fee is $120.,FIXED_AMOUNT",
            "Remote work is allowed.,Remote work is prohibited.,PERMISSION",
            "Pets are permitted.,Pets are not permitted.,PERMISSION",
            "Staff must log access.,Staff must not log access.,OBLIGATION"
    })
    void explicitConflictOverridesModelAgreement(String left, String right, String reason) {
        var row = compare(left, right, "S 1,2");
        assertEquals(List.of(new ContradictionDetector.Finding(10, 20, reason)), row.conflicts());
        assertEquals(List.of(2, 7), row.quotes().stream().map(Quote::pageNumber).toList());
    }

    @ParameterizedTest
    @CsvSource({
            "Staff receive 20 days.,Interns receive 25 days.",
            "The notice period is 2 weeks.,Contractors must give 3 weeks of notice.",
            "The upload quota is 4 GB.,The upload quota is 4096 MB.",
            "Annual leave is 20 days.,Annual leave is 4 weeks.",
            "Annual leave is at least 20 days.,Annual leave is 25 days.",
            "Leave in 2025 is 20 days.,Leave in 2026 is 25 days.",
            "Pets are permitted indoors.,Pets are forbidden outdoors.",
            "If approved staff must travel.,If approved staff must not travel.",
            "The fee is $10.,The fee is $10 per month."
    })
    void uncertainCasesRemainReviewOnlyDespiteModelVerdict(String left, String right) {
        var row = compare(left, right, "C 1,2");
        assertTrue(row.conflicts().isEmpty());
        assertEquals("REVIEW", row.kind());
    }

    @Test
    void recognizesWordingAndFormattingChangesOffline() {
        assertEquals("EQUIVALENT", compare("Pets are permitted.", "Pets are allowed.", "").kind());
        assertEquals("EQUIVALENT", compare("The fee is $10.", "The fee is $10.00.", "").kind());
    }

    @Test
    void onlyIdentifiesTheDisagreeingPairs() {
        var row = PdfComparison.align(List.of(new Quote(1, 2, "Leave is 20 days."),
                new Quote(2, 3, "Leave is 20 days."), new Quote(3, 8, "Leave is 25 days.")), "")
                .rows().getFirst();
        assertEquals(List.of(new ContradictionDetector.Finding(1, 3, "FIXED_AMOUNT"),
                new ContradictionDetector.Finding(2, 3, "FIXED_AMOUNT")), row.conflicts());
    }
}
