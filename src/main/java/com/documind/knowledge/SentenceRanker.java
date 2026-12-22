package com.documind.knowledge;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Local second pass. Prefer compact sentences containing the query terms. */
final class SentenceRanker {
    private SentenceRanker() {}

    static double score(Set<String> query, String text) {
        var words = HybridSearch.terms(text);
        int length = words.size();
        words.retainAll(query);
        return words.size() / Math.sqrt(8.0 + length);
    }

    static List<EvidenceAnswer.Claim> order(List<EvidenceAnswer.Claim> choices, String question) {
        var query = HybridSearch.terms(question);
        record Scored(EvidenceAnswer.Claim claim, double score) {}
        return choices.stream()
                .filter(c -> !c.text().startsWith("#") && !c.text().endsWith("{"))
                .map(c -> new Scored(c, score(query, c.text())))
                .sorted(Comparator.comparingDouble(Scored::score).reversed())
                .map(Scored::claim).toList();
    }

    static boolean supports(String question, String passage, String phrase) {
        if (phrase.isBlank() || phrase.equalsIgnoreCase("NONE") || !passage.contains(phrase)) return false;
        var extra = HybridSearch.terms(phrase);
        extra.removeAll(HybridSearch.terms(question));
        // Repeating the question is not evidence. Quantitative questions need a concrete value.
        if (question.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(count|maximum|minimum|many|much)\\b.*")
                && !phrase.matches(".*[0-9].*")) return false;
        return !extra.isEmpty();
    }

    // Used only for verbatim PDF evidence after the model declines. Require topic coverage
    // and the requested answer type. A related topic alone cannot supply a missing detail.
    static boolean directAnswer(String question, String text) {
        if (text.length() > 300 || !text.matches(".+[.!]$")) return false;
        String q = question.strip().toLowerCase(java.util.Locale.ROOT);
        String sentence = text.toLowerCase(java.util.Locale.ROOT);
        var terms = HybridSearch.terms(q);
        var words = HybridSearch.terms(text);
        if (q.startsWith("how many ") || q.startsWith("how long ")) {
            terms.removeAll(Set.of("many", "long", "provided", "given"));
            if (terms.size() < 2 || !words.containsAll(terms)) return false;
            if (q.startsWith("how long ")) {
                return sentence.matches(".*\\b\\d+\\s+(?:minutes?|hours?|days?|weeks?|months?|years?)\\b.*");
            }
            String unit = q.substring(9).split("\\s+")[0].replaceAll("[^a-z]", "");
            return !unit.isEmpty() && sentence.matches(".*\\b\\d+\\s+" + unit + "\\b.*");
        }
        if (q.startsWith("who ")) {
            terms.removeAll(Set.of("who", "gets", "receives"));
            if (terms.size() < 2 || !words.containsAll(terms)) return false;
            // The actor must appear before the requested action or as an explicit beneficiary.
            String action = q.substring(4).replaceFirst("\\?$", "");
            if (sentence.endsWith(" " + action + ".")) return true;
            if (!q.matches("who (gets|receives) .+")) return false;
            return sentence.matches(".*\\b(for|to) (?:the )?[a-z]+(?: [a-z]+)?[.!]$");
        }
        if (q.startsWith("is ") || q.startsWith("are ")) {
            // Only accept a direct restatement, including explicit negation.
            String statement = sentence.replaceFirst("\\b(is|are) (?:not )?", "").replaceFirst("[.!]$", "");
            return terms.size() >= 2 && statement.equals(q.replaceFirst("^(is|are) ", "").replaceFirst("\\?$", ""));
        }
        return false;
    }

    static boolean strongMatch(String question, String text) {
        Set<String> query = HybridSearch.terms(question);
        return query.size() >= 2 && HybridSearch.terms(text).containsAll(query)
                && text.length() < 320 && text.matches(".*[.!?]$");
    }
}
