package com.documind.knowledge;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PdfComparisonTest {
    @Test
    void preservesPagesAcrossThreePdfsAndNeverInventsMissingEvidence() {
        var common = "Employees receive health insurance.";
        var first = new PdfComparison.Quote(1, 2, "Annual leave is 20 days.");
        var second = new PdfComparison.Quote(2, 5, "Annual leave is 25 days.");
        var result = PdfComparison.align(List.of(first, second,
                new PdfComparison.Quote(1, 3, common), new PdfComparison.Quote(2, 4, common),
                new PdfComparison.Quote(3, 6, common)), "");
        assertEquals(2, result.rows().size());
        assertEquals(new PdfComparison.Row("DIFFERENCE", List.of(first, second)), result.rows().getFirst());
        assertEquals("SIMILARITY", result.rows().getLast().kind());
        assertEquals(3, result.rows().getLast().quotes().size());
    }

    @Test
    void ignoresIncorrectPositionalMatchesWhenPagesAreReversed() {
        var common = "Employees receive health insurance.";
        var quotes = List.of(new PdfComparison.Quote(1, 1, common),
                new PdfComparison.Quote(1, 2, "Annual leave is 20 days."),
                new PdfComparison.Quote(2, 1, "Annual leave is 25 days."),
                new PdfComparison.Quote(2, 2, common));
        var rows = PdfComparison.align(quotes, "S 1,3\nD 2,4").rows();
        assertEquals("SIMILARITY", rows.getFirst().kind());
        assertEquals(List.of(quotes.getFirst(), quotes.getLast()), rows.getFirst().quotes());
        assertEquals("DIFFERENCE", rows.getLast().kind());
    }

    @Test
    void flagsParaphrasesButRejectsEquivalenceWhenAmountsChange() {
        var days = List.of(new PdfComparison.Quote(1, 1, "Leave is 20 days."),
                new PdfComparison.Quote(2, 3, "Staff get 25 days off."));
        assertEquals("DIFFERENCE", PdfComparison.align(days, "S 1,2").rows().getFirst().kind());
        var same = List.of(days.getFirst(), new PdfComparison.Quote(2, 3, "Staff get 20 days off."));
        assertEquals("POSSIBLE_PARAPHRASE", PdfComparison.align(same, "S 1,2").rows().getFirst().kind());
    }

    @Test
    void modelCanOnlyAlignExistingIdsFromDistinctFiles() {
        var quotes = List.of(new PdfComparison.Quote(1, 1, "Payment is due in June."),
                new PdfComparison.Quote(1, 2, "The price is fixed."),
                new PdfComparison.Quote(2, 7, "Settlement occurs in July."));
        assertTrue(PdfComparison.align(quotes, "1,2\n1,99\n0,1\n1,1\nfake").rows().isEmpty());
        var result = PdfComparison.align(quotes, "1,3\n1,3");
        assertTrue(result.modelUsed());
        assertEquals(List.of(quotes.getFirst(), quotes.getLast()), result.rows().getFirst().quotes());
        assertEquals(1, result.rows().size());
    }
}
