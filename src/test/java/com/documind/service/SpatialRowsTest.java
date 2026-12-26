package com.documind.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpatialRowsTest {
    private SpatialRows.Word word(String text, float x) { return new SpatialRows.Word(text, x, x + 20); }

    @Test
    void validatesAlignmentAndPreservesLosses() {
        var years = List.of(word("2025", 100), word("2024", 200));
        var values = List.of(word("Output", 10), word("3,000", 100), word("(58)", 200));
        assertEquals("Grid | Output | 2025 = 3,000 ; 2024 = -58", SpatialRows.extract(List.of(years, values)));
        assertTrue(SpatialRows.extract(List.of(years, values.subList(0, 2))).isEmpty());
        assertTrue(SpatialRows.extract(List.of(years, List.of(word("Units", 0), word("3", 100), word("7", 310)))).isEmpty());
    }

    @Test
    void worksWithNamedColumns() {
        var plans = List.of(word("Silver", 100), word("Gold", 200));
        var row = List.of(word("Allowance", 0), word("20", 100), word("40", 200));
        assertTrue(SpatialRows.extract(List.of(plans, row)).contains("Gold = 40"));
    }

    @Test
    void columnSpacingDeterminesToleranceForRightAlignedValues() {
        var header = List.of(word("June", 75), word("30,", 97), word("2022", 125),
                word("June", 190), word("30,", 212), word("2023", 240));
        var data = List.of(word("Distance", 0), word("14", 160), word("30", 275));
        assertTrue(SpatialRows.extract(List.of(header, data)).contains("2023 = 30"));
    }

    @Test
    void shortSectionHeadingsKeepColumnAnchors() {
        var rows = List.of(List.of(word("2023", 120), word("2022", 220)),
                List.of(word("(audited)", 20)), List.of(word("Section", 20)),
                List.of(word("Details...", 20)),
                List.of(word("Assets", 20), word("35", 120), word("32", 220)));
        assertTrue(SpatialRows.extract(rows).contains("2023 = 35"));
    }
}
