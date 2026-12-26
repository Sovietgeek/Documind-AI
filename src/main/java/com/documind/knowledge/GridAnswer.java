package com.documind.knowledge;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.regex.Pattern;

/** Resolve operands in one cited row. Arithmetic is deterministic and never delegated to the model. */
final class GridAnswer {
    private static final Pattern ROW = Pattern.compile("Grid \\| ([^|\\n]+) \\| ([^|\\n]+)");
    private static final Pattern CELL = Pattern.compile("([\\p{L}\\d/]+) = (-?)([$£€]?)(\\d+(?:,\\d{3})*(?:\\.\\d+)?)(%| thousand| million| billion)?");
    private static final Set<String> FUNCTION = Set.of("the","a","of","for","and","in","to","on","by");
    private record Value(String header, BigDecimal number, String currency, String scale, int position) {
        String format(BigDecimal amount) { return currency + amount.stripTrailingZeros().toPlainString() + scale; }
    }

    private GridAnswer() {}

    static FormEvidence.Result find(String question, List<Passage> pages) {
        String q = question.toLowerCase(Locale.ROOT);
        String words = " " + normalize(q) + " ";
        Map<String, FormEvidence.Match> matches = new HashMap<>();
        for (var page : pages) {
            var rows = ROW.matcher(page.text());
            while (rows.find()) {
                String label = rows.group(1).strip();
                var terms = new HashSet<>(HybridSearch.terms(label));
                terms.removeAll(FUNCTION);
                // Match complete phrases so a narrower line item is not confused with a subtotal.
                if (terms.isEmpty() || !words.contains(" " + normalize(label) + " ")) continue;
                var values = new ArrayList<Value>();
                for (String cell : rows.group(2).split(" ; ")) {
                    var m = CELL.matcher(cell.strip());
                    if (!m.matches()) continue;
                    var ref = Pattern.compile("(?i)(?<![\\p{L}\\d])" + Pattern.quote(m.group(1)) + "(?![\\p{L}\\d])").matcher(q);
                    if (!ref.find()) continue;
                    values.add(new Value(m.group(1), new BigDecimal(m.group(2) + m.group(4).replace(",", "")),
                            m.group(3), Objects.toString(m.group(5), ""), ref.start()));
                }
                values.sort(Comparator.comparingInt(Value::position));
                if (values.isEmpty()) continue;
                String result = calculate(q, values);
                if (result == null) continue;
                String answer = label + " · " + result;
                matches.put(answer, new FormEvidence.Match(page, rows.group().strip(), 1, answer));
            }
        }
        if (matches.isEmpty()) {
            // A single excerpt is not a computed answer. Never let a missing operand become a guessed result.
            if (q.matches(".*\\b(sum|combined|average|ratio|change|difference|increase|growth|decrease)\\b.*")
                    && q.matches(".*\\b(?:19|20)\\d{2}\\b.*\\b(?:19|20)\\d{2}\\b.*"))
                return new FormEvidence.Result(FormEvidence.Intent.STRUCTURED, null, false);
            return null;
        }
        return new FormEvidence.Result(FormEvidence.Intent.STRUCTURED, matches.values().iterator().next(), matches.size() > 1);
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\d]+", " ").strip();
    }

    private static String calculate(String q, List<Value> values) {
        if (values.isEmpty()) return null;
        Value a = values.getFirst();
        boolean ratio = q.matches(".*\\bratio\\b.*");
        boolean average = q.matches(".*\\b(average|mean)\\b.*");
        boolean sum = q.matches(".*\\b(sum|combined|total of)\\b.*");
        boolean delta = q.matches(".*\\b(change|growth|difference|increase|decrease|grew|fall|decline|more|less)\\b.*");
        if (values.size() == 1) {
            if (ratio || average || sum || delta || q.matches(".*\\b(19|20)\\d{2}\\b.*\\b(19|20)\\d{2}\\b.*")) return null;
            return a.header + " = " + a.format(a.number);
        }
        if (values.size() != 2) return null;
        Value b = values.getLast();
        if (!a.scale.equals(b.scale) || (!a.currency.equals(b.currency) && !a.currency.isEmpty() && !b.currency.isEmpty())) return null;
        String inputs = a.header + " → " + b.header + " · ";
        BigDecimal x = a.number, y = b.number;
        if (average || sum) {
            BigDecimal total = x.add(y);
            return inputs + (average ? "Average = " + a.format(total.divide(BigDecimal.valueOf(2))) : "Sum = " + a.format(total));
        }
        if (ratio) return y.signum() == 0 ? null : inputs + "Ratio = " + x.divide(y, 4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        if (!delta) return null;
        BigDecimal difference = y.subtract(x);
        if ((q.contains("percent") && !q.contains("percentage point")) || q.contains("%")) {
            if (x.signum() <= 0 || !q.contains("from")) return null;
            return inputs + "Change = " + difference.movePointRight(2).divide(x, 2, RoundingMode.HALF_UP) + "%";
        }
        if (q.contains("difference") || q.contains("between")) difference = difference.abs();
        else if (!q.contains("from")) return null;
        return inputs + "Difference = " + (a.scale.equals("%") ? difference.toPlainString() + " percentage points" : a.format(difference));
    }
}
