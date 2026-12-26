package com.documind.knowledge;

import java.util.*;
import java.util.regex.Pattern;

/** Match complete, page-local cells and explicit dates or amounts before free-text ranking. */
final class StructuredEvidence {
    private static final Pattern CELL = Pattern.compile("Cell \\| ([^|\\n]+) \\| ([^|\\n]+) \\| ([£$€]?-?[\\d,]+(?:\\.\\d+)?(?: million)?)");
    private static final Pattern DATE = Pattern.compile("(?i)\\d{1,2}.{0,5}(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]* 20\\d\\d");
    private static final Pattern MONEY = Pattern.compile("[£$€][\\d,]+|[\\d,]+ (?:GBP|USD|EUR)");
    private static final Pattern CLOCK = Pattern.compile("(?i)\\d{1,2}:\\d\\d\\s*[ap]\\.?m\\.?");
    private StructuredEvidence() {}

    // Extract the target term, then require an explicit definition or start clause nearby.
    private static final Pattern TERM = Pattern.compile("^(?:who counts as|what is meant by|define|who qualifies as) (?:a |an |the )?(.+)$");
    private static final Pattern START = Pattern.compile("^when does (?:the )?(.+) (?:start|begin)$");

    private static void definition(String q, Passage page, Map<String, FormEvidence.Match> matches) {
        var term = TERM.matcher(q);
        var start = START.matcher(q);
        String anchor;
        if (term.matches()) anchor = Pattern.quote(term.group(1)) + "\\s+(?:a|an|means|is)\\s+";
        else if (start.matches()) anchor = Pattern.quote(start.group(1)) + "\\s+(?:starts|begins)\\s+";
        else return;
        var clause = Pattern.compile("(?i)\\b" + anchor + "[^.?!]{4,320}[.?!]").matcher(page.text());
        while (clause.find()) matches.put(clause.group(), new FormEvidence.Match(page, clause.group(), 1));
    }

    static FormEvidence.Result find(String question, List<Passage> pages) {
        String q = normalize(question);
        var matches = new LinkedHashMap<String, FormEvidence.Match>();
        for (var page : pages) {
            definition(q, page, matches);
            var cells = CELL.matcher(page.text());
            while (cells.find()) {
                String period = normalize(cells.group(2));
                var row = new HashSet<>(List.of(normalize(cells.group(1)).split(" ")));
                row.removeAll(Set.of("to", "of", "the", "per"));
                if (row.isEmpty() || !row.stream().allMatch(w -> (" " + q + " ").contains(" " + w + " "))) continue;
                if (!q.contains(period) && !q.contains(period.replaceFirst(" (20\\d\\d)$", " of $1"))) continue;
                if (q.matches(".*\\b(change|difference|increase|decrease|compare|ratio|growth|total of)\\b.*")) continue;
                if (!EvidenceVerifier.supports(question, cells.group())) continue;
                matches.put(cells.group(), new FormEvidence.Match(page, cells.group(), 1));
            }
        }
        if (matches.isEmpty()) {
            for (var page : pages) {
                // Require both a specific field name and a nearby value of the requested type.
                for (var line : page.text().split("\\R|(?<=[.!?])(?<![AaPp]\\.[Mm]\\.)\\s+(?=[A-Z])")) {
                    String text = normalize(line);
                    if (line.length() > 900) continue;
                    boolean found = false;
                    if (q.contains("time") && q.contains("effective") && text.contains("effective")
                            && CLOCK.matcher(line).find()) found = true;
                    if (q.contains("who") && q.contains("return") && q.contains("expense")
                            && text.contains("return") && text.contains("your expense")) found = true;
                    if (DATE.matcher(line).find()) {
                        if (q.contains("contract") && q.contains("take effect") && text.contains("contract is effective")) found = true;
                        if (q.contains("circulation date") && text.contains("circulation date")) found = true;
                    }
                    if (MONEY.matcher(line).find()) {
                        if (q.contains("contract value") && text.contains("contract value")
                                && (!q.contains("excluding vat") || text.matches(".*\\b(ex|excluding) vat\\b.*"))) found = true;
                        if (q.contains("nominal amount") && text.contains("nominal amount") && text.contains("up to")) found = true;
                    }
                    if (found) matches.put(line, new FormEvidence.Match(page, line, 1));
                }
            }
        }
        if (matches.isEmpty()) return null;
        return new FormEvidence.Result(FormEvidence.Intent.STRUCTURED, matches.values().iterator().next(), matches.size() > 1);
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").strip().replaceAll("\\bfees\\b", "fee");
    }
}
