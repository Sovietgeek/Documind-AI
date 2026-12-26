package com.documind.knowledge;

import java.util.*;
import java.util.regex.Pattern;

/** Enforce hard constraints separately from similarity. A nearby topic is not proof of a value. */
final class EvidenceVerifier {
    private static final Pattern PERIOD = Pattern.compile("\\b(?:quarter|year|months) ended\\b");
    private static final Pattern YEAR = Pattern.compile("\\b20\\d\\d\\b");
    private static final Pattern AMOUNT = Pattern.compile("[$£€]\\s*\\d|\\d[\\d,.]*\\s+(million|billion|thousand|dollars)");
    private static final Pattern FINANCIAL = Pattern.compile("\\b(net sales|net revenue|expenses|cost of sales|operating income|gross profit|dividends|cash returns|repurchas\\w*)\\b");
    private static final Pattern ACTION = Pattern.compile("\\b(register|registration|registered|registering)\\b");

    private EvidenceVerifier() {}

    static boolean supports(String question, String quote) {
        String q = question.toLowerCase(Locale.ROOT);
        String text = quote.toLowerCase(Locale.ROOT);
        if (ACTION.matcher(q).find() && !ACTION.matcher(text).find()) return false;
        if (q.contains("full-year") || q.contains("full year")) {
            if (text.contains("quarter") && !text.matches("(?s).*full[ -]year.*")) return false;
        }
        if (FINANCIAL.matcher(q).find() && !q.matches(".*\\b(rate|change|margin|growth|increase|decrease|percent|why|how many)\\b.*")
                && q.matches(".*\\b(what|how much)\\b.*") && !AMOUNT.matcher(text).find()
                && !text.matches(".*\\d million.*")) return false;
        // Do not return a flattened rate table when a dated cell is required.
        if (PERIOD.matcher(q).find() && FINANCIAL.matcher(q).find()) {
            if (!text.startsWith("cell |") && (text.contains("rate analysis") || text.length() > 400)) return false;
            var years = YEAR.matcher(q);
            while (years.find()) if (!text.contains(years.group())) return false;
        }
        if (text.startsWith("cell |")) {
            String[] fields = text.split(" \\| ");
            if (fields.length != 4) return false;
            String period = fields[2].replace(",", "");
            if (!q.replace(",", "").contains(period) && !q.contains(period.replaceFirst(" (20\\d\\d)$", " of $1"))) return false;
            if (q.matches(".*\\b(change|difference|ratio|growth|compare)\\b.*")) return false;
        }
        return true;
    }

    /** Re-score a bounded list of eligible sentences, retaining the exact original citation. */
    static List<PolicyEvidence.Candidate> rerank(List<PolicyEvidence.Candidate> candidates,
                                                float[] query, List<float[]> vectors) {
        if (candidates.size() != vectors.size()) return candidates;
        var ranked = new ArrayList<PolicyEvidence.Candidate>();
        for (int i = 0; i < candidates.size(); i++) {
            var c = candidates.get(i);
            double semantic = HybridSearch.cosine(query, vectors.get(i));
            ranked.add(new PolicyEvidence.Candidate(c.claim(), c.score() + 5 * semantic, c.direct()));
        }
        ranked.sort(Comparator.comparingDouble(PolicyEvidence.Candidate::score).reversed());
        return ranked;
    }
}
