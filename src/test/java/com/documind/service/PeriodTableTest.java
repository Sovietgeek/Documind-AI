package com.documind.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PeriodTableTest {
    @Test
    void changeColumnsAreNeverReportedAsMoney() {
        String table = """
                Three Months Ended Twelve Months Ended
                April 1, April 2, April 1, April 2,
                (millions) 2025 2024 (a) Change 2025 2024 (a) Change
                Service expenses (b) 12 14 (14.3) 80 92 (13.0)
                """;
        String cells = TableCells.extract(table);
        assertEquals(4, cells.lines().count());
        assertTrue(cells.contains("Service expenses | Twelve Months Ended April 1, 2025 | 80 million"));
        assertFalse(cells.contains("14.3 million"));
    }

    @Test
    void numericDatesAndLossesArePreserved() {
        String table = """
                (in millions)
                Quarter Ended Year Ended
                3/31/2025 3/31/2024 3/31/2025 3/31/2024
                Net income $ 50 $ (30) $ 100 $ 200
                """;
        assertTrue(TableCells.extract(table).contains("Quarter Ended March 31, 2024 | $-30 million"));
        assertTrue(TableCells.extract(table.replace("3/31/", "3/32/")).isEmpty());
        assertTrue(TableCells.extract(table.replace("$ 200", "")).isEmpty());
    }
}
