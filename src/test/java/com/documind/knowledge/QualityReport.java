package com.documind.knowledge;

import com.documind.knowledge.KnowledgeService.Answer;
import com.documind.knowledge.QualityBenchmarkTest.Run;

import java.util.*;

import static com.documind.knowledge.QualityBenchmarkTest.*;

/** Score the original HTTP responses against human-written labels, never against another LLM. */
final class QualityReport {
    private int topOne, topThree, answered, correctAnswers, unsupported, citations, validCitations;
    private int falseAnswers, unavailable, tp, tn, fp, fn, missing;
    private double reciprocalRanks;
    private final StringBuilder details = new StringBuilder();

    static String evaluate(Run run) {
        var report = new QualityReport();
        for (int i = 0; i < CASES.size(); i++) {
            Pair pair = CASES.get(i);
            report.question(run, pair.question(), i + 1, pair.first());
        }
        for (String question : ABSENT) report.question(run, question, 0, null);
        report.details.append("\n## Contradiction cases\n\n| Topic | Expected | Detected | Sources |\n|---|---|---|---|\n");
        for (int i = 0; i < CASES.size(); i++) report.compare(run, CASES.get(i), i + 1);
        return report.summary(run) + report.details;
    }

    private void question(Run run, String question, int page, String gold) {
        Answer answer = Objects.requireNonNull(run.answers().get(question));
        int rank = 0;
        if (gold != null) {
            for (int i = 0; i < answer.hits().size(); i++) {
                var source = answer.hits().get(i).source();
                if (Objects.equals(source.documentId(), run.first()) && Objects.equals(source.pageNumber(), page)) {
                    rank = i + 1;
                    break;
                }
            }
            if (rank == 1) topOne++;
            if (rank > 0 && rank <= 3) topThree++;
            if (rank > 0) reciprocalRanks += 1.0 / rank;
        }

        String result = answer.outcome();
        if ("SEARCH_ONLY".equals(result)) unavailable++;
        if ("ANSWERED".equals(result)) {
            answered++;
            boolean grounded = !answer.claims().isEmpty();
            var quotes = new ArrayList<String>();
            for (var claim : answer.claims()) {
                int index = claim.citation() - 1;
                var source = index >= 0 && index < answer.hits().size() ? answer.hits().get(index).source() : null;
                // A genuine quote can still be irrelevant. Score content separately from attribution.
                boolean supported = gold != null && gold.equals(claim.text());
                grounded &= supported;
                citations++;
                if (supported && source != null && Objects.equals(source.documentId(), run.first())
                        && Objects.equals(source.pageNumber(), page) && source.text().contains(claim.text())) {
                    validCitations++;
                }
                quotes.add(claim.text() + (source == null ? " (invalid citation)" : " (p. " + source.pageNumber() + ")"));
            }
            if (!grounded) unsupported++;
            if (gold == null) falseAnswers++;
            if (grounded) correctAnswers++;
            result = (grounded ? "" : "**Unsupported** ") + String.join(" / ", quotes);
        }
        details.append("| ").append(question).append(" | ").append(page == 0 ? "Absent" : "A p. " + page)
                .append(" | ").append(rank == 0 ? "—" : rank).append(" | ").append(result).append(" |\n");
    }

    private void compare(Run run, Pair pair, int page) {
        int other = CASES.size() + 1 - page;
        var rows = run.answers().get(pair.topic()).comparison().rows();
        // Missing or wrongly aligned evidence must never earn a true negative.
        var match = rows.stream().filter(row -> row.quotes().contains(new PdfComparison.Quote(run.first(), page, pair.first()))
                && row.quotes().contains(new PdfComparison.Quote(run.second(), other, pair.second()))).findFirst();
        String detected;
        if (match.isEmpty()) {
            missing++;
            detected = "Missing pair";
        } else {
            var row = match.get();
            if (!row.conflicts().isEmpty()) {
                if (pair.conflict()) tp++; else fp++;
                detected = "Conflict";
            } else if ("REVIEW".equals(row.kind())) {
                missing++;
                detected = "Review";
            } else {
                if (pair.conflict()) fn++; else tn++;
                detected = "No flag";
            }
        }
        details.append("| ").append(pair.topic()).append(" | ").append(pair.conflict() ? "Conflict" : "Compatible")
                .append(" | ").append(detected).append(" | A p. ").append(page).append(", B p. ").append(other).append(" |\n");
    }

    static String rate(int numerator, int denominator) {
        return denominator == 0 ? "N/A" : String.format(Locale.ROOT, "%.1f%% (%d/%d)",
                100.0 * numerator / denominator, numerator, denominator);
    }

    private String summary(Run run) {
        int n = CASES.size();
        long positives = CASES.stream().filter(Pair::conflict).count();
        return """
                # DocuMind · PDF quality benchmark

                Local run %s · Two synthetic PDFs · %s

                | Metric | Result |
                |---|---|
                | Retrieval hit rate @1 | %s |
                | Retrieval hit rate @3 | %s |
                | Mean reciprocal rank @5 | %.3f |
                | Citation accuracy | %s |
                | Unsupported answer rate (hallucination proxy) | %s |
                | Correct answers on answerable prompts | %s |
                | False answers on absent facts | %s |
                | Contradiction accuracy including unresolved cases | %s |
                | Conflict precision | %s |
                | Conflict recall | %s |

                TP %d · TN %d · FP %d · FN %d · Unresolved %d · Search-only responses %d

                Each question has one gold page or no answer. Citation accuracy requires the expected file, page and exact supporting quote.
                Unsupported rate counts answered prompts containing any non-gold quote. This strict proxy includes irrelevant answers.
                Abstentions do not enter that denominator. Missing comparisons and reviews earn no accuracy credit.
                These results describe this small English fixture only.

                ## Question cases

                | Question | Expected | Rank | Response |
                |---|---|---|---|
                """.formatted(run.time(), run.answers().get(CASES.getFirst().question()).mode(),
                rate(topOne,n), rate(topThree,n), reciprocalRanks/n, rate(validCitations,citations),
                rate(unsupported,answered), rate(correctAnswers,n), rate(falseAnswers,ABSENT.size()),
                rate(tp+tn,n),rate(tp,tp+fp),rate(tp,(int) positives),tp,tn,fp,fn,missing,unavailable);
    }
}
