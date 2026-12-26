package com.documind.knowledge;

import java.util.*;
import java.util.function.ToDoubleFunction;

/** Exact rankings over one bounded selection. The input order breaks score ties. */
final class HybridSearch {
    private static final int DEPTH = 20;
    private static final double K1 = 1.2, B = 0.75;
    private static final Set<String> STOP = Set.of("what", "where", "how", "when", "which", "is",
            "the", "to", "and", "an", "a", "does", "do", "in", "on", "of", "for", "are", "this", "my");

    public record Hit(Passage source, Integer lexicalRank, Integer vectorRank, double score) {}

    static Set<String> terms(String text) {
        return counts(text).keySet();
    }

    private static Map<String, Integer> counts(String text) {
        Map<String, Integer> counts = new HashMap<>();
        String normalized = text.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
        for (String token : normalized.split("[^\\p{L}\\p{M}\\p{N}]+")) {
            if (!token.isBlank() && !STOP.contains(token)) counts.merge(token, 1, Integer::sum);
        }
        return counts;
    }

    static List<Hit> search(String question, List<Passage> passages, Map<String, Double> cosine) {
        var query = terms(question);
        List<Map<String, Integer>> documents = passages.stream().map(p -> counts(p.text())).toList();
        Map<String, Integer> frequencies = new HashMap<>();
        int[] lengths = new int[documents.size()];
        for (int i = 0; i < documents.size(); i++) {
            var doc = documents.get(i);
            lengths[i] = doc.values().stream().mapToInt(Integer::intValue).sum();
            for (String term : doc.keySet()) frequencies.merge(term, 1, Integer::sum);
        }
        double average = Math.max(1, Arrays.stream(lengths).average().orElse(1));
        Map<String, Double> lexical = new HashMap<>();
        for (int i = 0; i < documents.size(); i++) {
            double score = 0;
            double normalization = K1 * (1 - B + B * lengths[i] / average);
            for (String term : query) {
                int tf = documents.get(i).getOrDefault(term, 0);
                if (tf == 0) continue;
                int df = frequencies.get(term);
                double idf = Math.log1p((documents.size() - df + 0.5) / (df + 0.5));
                score += idf * tf * (K1 + 1) / (tf + normalization);
            }
            lexical.put(passages.get(i).key(), score);
        }
        var keywords = rank(passages, p -> lexical.get(p.key()));
        var semantic = rank(passages, p -> cosine.getOrDefault(p.key(), 0.0));
        return passages.stream().map(p -> {
            Integer left = keywords.get(p.key()), right = semantic.get(p.key());
            return new Hit(p, left, right, reciprocal(left) + reciprocal(right));
        }).filter(hit -> hit.score() > 0).sorted(Comparator.comparingDouble(Hit::score).reversed()).toList();
    }

    private static Map<String, Integer> rank(List<Passage> passages, ToDoubleFunction<Passage> score) {
        Map<String, Integer> ranks = new HashMap<>();
        passages.stream().filter(p -> score.applyAsDouble(p) > 0)
                .sorted(Comparator.comparingDouble(score).reversed()).limit(DEPTH)
                .forEachOrdered(p -> ranks.put(p.key(), ranks.size() + 1));
        return ranks;
    }

    private static double reciprocal(Integer rank) {
        return rank == null ? 0 : 1.0 / (60 + rank);
    }

    static double cosine(float[] a, float[] b) {
        if (a.length != b.length) throw new IllegalArgumentException("Embedding dimensions differ");
        double dot = 0, aa = 0, bb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            aa += a[i] * a[i];
            bb += b[i] * b[i];
        }
        return aa == 0 || bb == 0 ? 0 : dot / Math.sqrt(aa * bb);
    }

    private HybridSearch() {}
}
