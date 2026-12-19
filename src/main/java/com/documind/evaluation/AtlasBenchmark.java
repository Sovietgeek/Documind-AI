package com.documind.evaluation;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.function.ToDoubleFunction;

final class AtlasBenchmark {
    record Claim(String text, String location) {}
    record Sample(String group, String question, String reference, long elapsedMs, String outcome,
                  boolean warning, boolean hybrid, List<Claim> claims,
                  Double bm25, Double vector, Double hybridRecall) {
        @JsonProperty("exactAnswer")
        boolean exactAnswer() {
            return reference != null && outcome.equals("ANSWERED") && claims.size() == 1
                    && claims.getFirst().text().equals(reference);
        }
    }

    record Score(long count, int total) {}
    record Retrieval(String group, int questions, double bm25, double vector, double hybrid) {}
    record Run(String version, Score exactAnswers, Score unsupportedResponses, Score conflicts,
               int citedSpans, long p50, long p95, List<Retrieval> recall, List<Sample> cases) {}

    static Run summarize(String version, List<Sample> cases) {
        var answerable = group(cases, "answerable");
        var absent = group(cases, "absent");
        var conflicting = group(cases, "conflicting");
        var durations = cases.stream().mapToLong(Sample::elapsedMs).sorted().toArray();
        return new Run(version,
                new Score(answerable.stream().filter(Sample::exactAnswer).count(), answerable.size()),
                new Score(absent.stream().filter(s -> !s.outcome().equals("INSUFFICIENT_EVIDENCE")).count(), absent.size()),
                new Score(conflicting.stream().filter(Sample::warning).count(), conflicting.size()),
                cases.stream().mapToInt(s -> s.claims().size()).sum(),
                percentile(durations, 50), percentile(durations, 95),
                List.of(recall("answerable", answerable), recall("conflicting", conflicting)), cases);
    }

    private static List<Sample> group(List<Sample> cases, String name) {
        return cases.stream().filter(s -> s.group().equals(name)).toList();
    }

    private static Retrieval recall(String group, List<Sample> rows) {
        return new Retrieval(group, rows.size(), mean(rows, Sample::bm25),
                mean(rows, Sample::vector), mean(rows, Sample::hybridRecall));
    }

    private static double mean(List<Sample> rows, ToDoubleFunction<Sample> metric) {
        return rows.stream().mapToDouble(metric).average().orElseThrow();
    }

    // Nearest rank, matching the original benchmark report.
    static long percentile(long[] sorted, int percentile) {
        return sorted[(int) Math.ceil(sorted.length * percentile / 100.0) - 1];
    }

    private AtlasBenchmark() {}
}
