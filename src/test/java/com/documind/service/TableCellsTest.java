package com.documind.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TableCellsTest {
    private static final String HEADER = "Dollar amounts are in millions\nThird Quarter Full Year\n2025 2024 2025 2024\n";

    @Test
    void preservesUnitsPeriodAndLossSign() {
        String cells = TableCells.extract(HEADER + "Revenue .... 123 (456) 700 800");
        assertTrue(cells.contains("Revenue | Third Quarter 2024 | $-456 million"));
        assertTrue(cells.contains("Revenue | Full Year 2025 | $700 million"));
    }

    @Test
    void skipsIncompleteRowsAndUnknownUnits() {
        assertEquals("", TableCells.extract(HEADER + "Income ... 1 2 3"));
        assertEquals("", TableCells.extract(HEADER.replace("millions", "billions") + "Income ... 1 2 3 4"));
    }

    @Test
    void preservesPlanLimits() {
        assertTrue(TableCells.extract("Dental care Basic Premium\nPer claim Up to £500 Up to £900")
                .contains("Dental care Per claim | Premium | £900"));
    }

    @Test
    void comparativeAmountsNeverUseTheChangeColumn() {
        String raw = """
                (In millions except per share data)
                Six Months Ended
                March 31, March 31, %
                2025 2024 Change
                Sales $ 1,021 $ 999 2
                Profit 123 456 (73)
                """;
        var cells = TableCells.extract(raw);
        assertEquals(4, cells.lines().count());
        assertTrue(cells.contains("Profit | Six Months Ended March 31, 2024 | $456 million"));
        assertFalse(cells.contains("$73 million"));
    }

    @Test
    void singlePlanExcessIncludesPlanName() {
        var cells = TableCells.extract("Standard Vehicle Cover\nSection Basic\nCompulsory Excesses\nWindshield £70");
        assertEquals("Cell | compulsory Windshield excess | Standard Vehicle Cover | £70", cells);
    }
}
