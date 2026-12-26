package com.documind.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Serialize unambiguous cells alongside the original page. Never infer values for missing columns. */
final class TableCells {
    private static final Pattern PERIODS = Pattern.compile(
            "(?i)((?:First|Second|Third|Fourth) Quarter) (Full Year)");
    private static final Pattern ROW = Pattern.compile("(.+?)\\s*\\.{3,}\\s*(.+)");
    private static final Pattern AMOUNT = Pattern.compile("-?\\d{1,3}(?:,\\d{3})*(?:\\.\\d+)?|\\d+");
    private static final Pattern LIMITS = Pattern.compile("(.+?) Up to ([£$€][\\d,]+) Up to ([£$€][\\d,]+)");

    private TableCells() {}


    // In comparative statements the last column is a percent change, never a currency value.
    private static final Pattern DATES = Pattern.compile("([A-Za-z]+ \\d{1,2},) ([A-Za-z]+ \\d{1,2},) %");
    private static final Pattern COMPARISON = Pattern.compile("([A-Za-z &,-]+?) \\$? ?([\\d,]+) \\$? ?([\\d,]+) (?:\\(?\\d+\\)?|—)");

    private static void comparative(List<String> lines, List<String> cells) {
        for (int i = 3; i < lines.size(); i++) {
            if (!lines.get(i).matches("20\\d\\d 20\\d\\d Change")) continue;
            var dates = DATES.matcher(lines.get(i - 1));
            String period = lines.get(i - 2);
            if (!dates.matches() || !period.matches("(Three|Six|Nine|Twelve) Months Ended")
                    || !lines.get(i - 3).startsWith("(In millions")) continue;
            String[] years = lines.get(i).split(" ");
            if (i + 1 >= lines.size() || !lines.get(i + 1).contains("$")) continue;
            for (int j = i + 1; j < lines.size(); j++) {
                var row = COMPARISON.matcher(lines.get(j));
                if (!row.matches()) break;
                for (int col = 0; col < 2; col++) {
                    cells.add("Cell | " + row.group(1) + " | " + period + " " + dates.group(col + 1)
                            + " " + years[col] + " | $" + row.group(col + 2) + " million");
                }
            }
        }
    }

    // A single-plan schedule can have several limits. Preserve the plan and section on each row.
    private static void limits(List<String> lines, List<String> cells) {
        for (int i = 2; i < lines.size(); i++) {
            if (!lines.get(i).equalsIgnoreCase("Compulsory Excesses")
                    || !lines.get(i - 1).matches("Section [A-Za-z]+")) continue;
            for (int j = i + 1; j < lines.size(); j++) {
                var limit = Pattern.compile("([A-Za-z ]+) ([£€$][\\d,]+)").matcher(lines.get(j));
                if (!limit.matches()) break;
                cells.add("Cell | compulsory " + limit.group(1) + " excess | " + lines.get(i - 2)
                        + " | " + limit.group(2));
            }
        }
    }

    static String extract(String raw) {
        var lines = raw.lines().map(s -> s.strip().replaceAll("\\s+", " "))
                .filter(s -> !s.isEmpty()).toList();
        var cells = new ArrayList<String>();
        PeriodTable.extract(lines, cells);
        comparative(lines, cells);
        limits(lines, cells);
        for (int i = 1; i < lines.size(); i++) {
            var limits = LIMITS.matcher(lines.get(i));
            var header = lines.get(i - 1).split(" ");
            if (limits.matches() && header.length >= 3 && header.length <= 6
                    && lines.get(i - 1).matches("[\\p{L} ]+")) {
                for (int col = 0; col < 2; col++) {
                    var label = String.join(" ", List.of(header).subList(0, header.length - 2));
                    cells.add("Cell | " + label + " " + limits.group(1) + " | "
                            + header[header.length - 2 + col] + " | " + limits.group(2 + col));
                }
            }
            var periods = PERIODS.matcher(lines.get(i - 1));
            if (!periods.matches() || !lines.get(i).matches("20\\d\\d 20\\d\\d 20\\d\\d 20\\d\\d")) continue;
            String[] years = lines.get(i).split(" ");
            if (!years[0].equals(years[2]) || !years[1].equals(years[3])) continue;
            String context = String.join(" ", lines.subList(Math.max(0, i - 5), i));
            if (!context.toLowerCase(java.util.Locale.ROOT).contains("dollar amounts are in millions")) continue;
            for (int j = i + 1; j < lines.size(); j++) {
                var row = ROW.matcher(lines.get(j));
                if (!row.matches()) break;
                if (row.group(1).toLowerCase(java.util.Locale.ROOT).contains("per share")) continue;
                // A PDF can put a space inside a digit group. Skip malformed values without shifting other columns.
                String values = row.group(2);
                boolean dollars = values.startsWith("$");
                String[] columns = dollars ? values.substring(1).split("\\$", -1) : values.split(" ");
                if (columns.length != 4) continue;
                for (int col = 0; col < 4; col++) {
                    String value = columns[col].strip().replaceFirst("^\\((.+)\\)$", "-$1");
                    if (!AMOUNT.matcher(value).matches()) continue;
                    cells.add("Cell | " + row.group(1).strip() + " | " + periods.group(col / 2 + 1)
                            + " " + years[col] + " | $" + value + " million");
                }
            }
        }
        return String.join("\n", cells);
    }
}
