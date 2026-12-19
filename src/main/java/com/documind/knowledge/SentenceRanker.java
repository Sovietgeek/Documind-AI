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

    static boolean strongMatch(String question, String text) {
        Set<String> query = HybridSearch.terms(question);
        return query.size() >= 2 && HybridSearch.terms(text).containsAll(query)
                && text.length() < 320 && text.matches(".*[.!?]$");
    }
}
