package com.documind.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

/** Two period groups, each with current and prior values, optionally followed by a change column. */
final class PeriodTable {
    private static final Pattern GROUPS = Pattern.compile("(?i)((?:Three Months|Quarter) Ended) ((?:Twelve Months|Year) Ended)");
    private static final Pattern DATE = Pattern.compile("[A-Z][a-z]+ \\d{1,2},");
    private static final Pattern YEAR = Pattern.compile("\\b20\\d\\d\\b");
    private static final DateTimeFormatter LABEL = DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.US);
    private static final DateTimeFormatter NUMERIC = DateTimeFormatter.ofPattern("M/d/uuuu", Locale.US)
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);

    private PeriodTable() {}

    static void extract(List<String> lines, List<String> result) {
        for (int i = 0; i + 2 < lines.size(); i++) {
            var groups = GROUPS.matcher(lines.get(i));
            if (!groups.matches()) continue;
            String dates = lines.get(i + 1);
            String years = lines.get(i + 2);
            boolean changes = years.endsWith("Change");
            String context = String.join(" ", lines.subList(Math.max(0, i - 4), i + 3)).toLowerCase(Locale.ROOT);
            if (!context.contains("millions") || context.contains("rate analysis")) continue;
            var labels = dates(dates, years, changes);
            if (labels.size() != 4 || !labels.subList(0, 2).equals(labels.subList(2, 4))) continue;
            String[] periods = {groups.group(1), groups.group(2)};
            // Preserve the source scale. A currency symbol is only supplied when present in the table.
            String currency = context.contains("$") || (i + 3 < lines.size() && lines.get(i + 3).contains("$")) ? "$" : "";
            for (int j = i + (changes ? 3 : 2); j < lines.size(); j++) {
                String row = lines.get(j).replaceAll("\\s+\\([a-z]\\)", "").replaceAll("\\$\\s*", "");
                if (row.toLowerCase(Locale.ROOT).contains("per share")) break;
                String[] parts = row.split(" (?=\\(?[\\d—-])", 2);
                if (parts.length != 2 || !parts[0].matches("[A-Za-z][A-Za-z ,&/-]+")) break;
                String[] values = parts[1].split(" ");
                if (values.length != (changes ? 6 : 4)) break;
                for (int col = 0; col < 4; col++) {
                    int index = changes && col >= 2 ? col + 1 : col;
                    String value = values[index].replaceFirst("^\\((.+)\\)$", "-$1");
                    if (!value.matches("-?\\d+(?:,\\d{3})*(?:\\.\\d+)?")) continue;
                    result.add("Cell | " + parts[0] + " | " + periods[col / 2] + " " + labels.get(col)
                            + " | " + currency + value + " million");
                }
            }
        }
    }

    private static List<String> dates(String dates, String years, boolean changes) {
        try {
            if (!changes) return Arrays.stream(dates.split(" "))
                    .map(s -> LocalDate.parse(s, NUMERIC).format(LABEL)).toList();
            var months = DATE.matcher(dates).results().map(m -> m.group()).toList();
            var numbers = YEAR.matcher(years).results().map(m -> m.group()).toList();
            if (months.size() != 4 || numbers.size() != 4 || years.split("Change", -1).length != 3) return List.of();
            var labels = new ArrayList<String>();
            for (int i = 0; i < 4; i++) labels.add(LocalDate.parse(months.get(i) + " " + numbers.get(i), LABEL).format(LABEL));
            return labels;
        } catch (DateTimeParseException invalidHeader) {
            return List.of();
        }
    }
}
