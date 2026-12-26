package com.documind.knowledge;

import com.documind.knowledge.PdfComparison.Quote;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Conservative checks on quoted clauses. A topic match alone is never proof of a conflict. */
final class ContradictionDetector {
    record Finding(long leftId, long rightId, String reason) {}
    private record Fact(String frame, String value, String kind) {}

    // Bounds, exceptions and alternatives can all make two different values compatible.
    private static final Pattern AMBIGUOUS = Pattern.compile(
            "\\b(if|unless|except|when|until|before|after|from|between|or|may|might|can|could|should|"
            + "approximately|about|around|typically|usually|minimum|maximum|within|over|under|"
            + "up to|at least|at most|less than|more than|not more|example|estimated|average)\\b|[<>~±?]");
    private static final Pattern NUMBER = Pattern.compile("(?<![\\p{L}\\d])\\d+(?:\\.\\d+)?(?![\\p{L}\\d])");
    private static final Pattern FIXED_AMOUNT = Pattern.compile(
            "^.+\\b(?:is|are|equals|costs|receive|receives|get|gets|provides|includes|lasts|pay|pays|entitled to)"
            + " (?:exactly )?(?:[$₹€£]|(?:usd|inr|eur|gbp) )?#"
            + "(?:%| (?:days?|weeks?|months?|years?|hours?|minutes?|bytes?|kb|mb|gb|tb|kib|mib|gib|tib|dollars?|rupees?|usd|inr|eur|gbp|percent))?"
            + "(?: (?:annually|monthly|per (?:day|week|month|year)))?$");
    // Match equivalent duration constructions before treating "must" as a binary obligation.
    private static final Pattern PERIOD = Pattern.compile(
            "^(?:the )?([a-z ]+) period (?:is|lasts) (\\d+) (days?|weeks?|months?|years?)$");
    private static final Pattern DURATION = Pattern.compile(
            "^(employees|staff|workers) must (?:give|provide) (\\d+) (days?|weeks?|months?|years?) of ([a-z ]+)$");

    private static final Pattern PERMISSION = Pattern.compile(
            "^(.+) (?:is|are) (allowed|permitted|prohibited|forbidden|not allowed|not permitted)( .*)?$");
    private static final Pattern OBLIGATION = Pattern.compile("^(.+) must (not )?(.+)$");

    static boolean sameFact(List<Quote> quotes) {
        Fact first = parse(quotes.getFirst().text());
        return first != null && quotes.stream().allMatch(q -> first.equals(parse(q.text())));
    }

    static boolean comparable(Quote a, Quote b) {
        Fact left = parse(a.text());
        Fact right = parse(b.text());
        return left != null && right != null && left.kind.equals(right.kind) && left.frame.equals(right.frame);
    }

    static List<Finding> inspect(List<Quote> quotes) {
        var findings = new ArrayList<Finding>();
        var facts = quotes.stream().map(q -> parse(q.text())).toList();
        // With three or more files only specific pairs may disagree. Preserve both source IDs.
        for (int i = 0; i < quotes.size(); i++) {
            Fact a = facts.get(i);
            if (a == null) continue;
            for (int j = i + 1; j < quotes.size(); j++) {
                Fact b = facts.get(j);
                if (b == null || !a.kind.equals(b.kind) || !a.frame.equals(b.frame)
                        || a.value.equals(b.value) || quotes.get(i).documentId() == quotes.get(j).documentId()) continue;
                findings.add(new Finding(quotes.get(i).documentId(), quotes.get(j).documentId(), a.kind));
            }
        }
        return List.copyOf(findings);
    }

    private static Fact parse(String text) {
        String clause = text.toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ").replaceFirst("[.!]$", "");
        if (AMBIGUOUS.matcher(clause).find()) return null;
        // In an employee policy, unqualified periods and general staff requirements share a scope.
        // Specific groups (e.g. contractors), extra conditions and different units stay separate.
        var period = PERIOD.matcher(clause);
        if (period.matches()) return duration(period.group(1), period.group(2), period.group(3));
        var duration = DURATION.matcher(clause);
        if (duration.matches()) return duration(duration.group(4), duration.group(2), duration.group(3));
        clause = clause.replaceAll("\\bgigabytes?\\b", "gb").replaceAll("\\bmegabytes?\\b", "mb")
                .replaceAll("\\bterabytes?\\b", "tb").replaceAll("\\bkilobytes?\\b", "kb");
        var permission = PERMISSION.matcher(clause);
        if (permission.matches() && !permission.group(1).contains(" not ")) {
            String action = permission.group(1) + (permission.group(3) == null ? "" : permission.group(3));
            String value = switch (permission.group(2)) {
                case "allowed", "permitted" -> "yes";
                default -> "no";
            };
            return new Fact(action, value, "PERMISSION");
        }
        var obligation = OBLIGATION.matcher(clause);
        if (obligation.matches() && !obligation.group(3).startsWith("not ")) {
            String action = obligation.group(1) + " " + obligation.group(3);
            return new Fact(action, obligation.group(2) == null ? "required" : "forbidden", "OBLIGATION");
        }

        // Mask exactly one amount. Keep the subject, scope, currency and unit in the comparison key.
        if (clause.contains(" not ") || clause.contains("#")) return null;
        var number = NUMBER.matcher(clause);
        if (!number.find()) return null;
        String value = new BigDecimal(number.group()).stripTrailingZeros().toPlainString();
        String frame = number.replaceFirst("#");
        if (!FIXED_AMOUNT.matcher(frame).matches() || frame.matches(".*\\d.*")) return null;
        return new Fact(frame, value, "FIXED_AMOUNT");
    }

    private static Fact duration(String subject, String amount, String unit) {
        return new Fact(subject.strip() + " period in " + unit.replaceFirst("s$", ""),
                new BigDecimal(amount).toPlainString(), "FIXED_AMOUNT");
    }

    private ContradictionDetector() {}
}
