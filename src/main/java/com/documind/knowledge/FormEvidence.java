package com.documind.knowledge;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Typed retrieval for form instructions. Look beyond the model's top five passages:
 * a short routing instruction can otherwise lose to a full page of repeated form names.
 * Match on normalized text, but return the original page substring.
 */
final class FormEvidence {
    enum Intent { PERCENT, PHONE, RECIPIENT, SIGNER, COUNT, CONDITION, STRUCTURED, OTHER }
    record Match(Passage page, String quote, double score, String calculation) {
        Match(Passage page, String quote, double score) { this(page, quote, score, null); }
    }
    record Result(Intent intent, Match best, boolean ambiguous) {
        boolean handled() { return intent != Intent.OTHER; }
    }

    private static final Pattern PERCENT = Pattern.compile("\\d+(?:[.,]\\d+)?\\s*(?:%|percent\\b|por ciento\\b)");
    private static final Pattern PHONE = Pattern.compile("(?:\\+?1[ .-]?)?\\(?\\d{3}\\)?[ .-]\\d{3}[ .-]\\d{4}");
    private static final Pattern RECIPIENT = Pattern.compile(
            "\\b(give|send|submit|return|deliver|provide|mail|entregue|envie|presente)\\b.{0,95}\\b(to|al|a la)\\s+\\S+");
    private static final Pattern FORM = Pattern.compile("\\b(?:form|formulario)\\s+([a-z]?\\d+[a-z]?)\\b");
    private static final Pattern LINE = Pattern.compile("\\b(?:line|linea)\\s+(\\d+[a-z]?)\\b");
    private static final Pattern COUNT = Pattern.compile("how many (?:calendar |business )?(hours?|employees?|months?|days?|weeks?|years?)\\b");
    private static final Pattern COUNTER = Pattern.compile("\\b(?:if|unless|except|cannot|not eligible|must|only|dependent|claimed|maximum|limit|eligible|more than|less than)\\b");
    private static final Pattern BREAK = Pattern.compile("(?<=[.!?।])\\s+|\\R+");
    private static final Set<String> GENERIC = Set.of("form","formulario","percentage","porcentaje","rate",
            "default","completed","correct","after","receive","received","claiming","sign","signed","filed",
            "each","payment","number","numero","phone","applies","apply","take","person","subject","toward");

    private static Intent classify(String q) {
        if (q.matches(".*\\b(percentage|percent|porcentaje|withholding rate|rate of withholding)\\b.*")) return Intent.PERCENT;
        if (q.matches(".*\\b(telephone|hotline|phone|telefono|linea de|linea directa)\\b.*")) return Intent.PHONE;
        if (q.matches(".*\\b(who|quien)\\b.*\\b(sign|signed|firma|firmar)\\b.*")) return Intent.SIGNER;
        if (q.matches(".*\\b(who|whom|quien)\\b.*\\b(form|formulario)\\b.*")
                && q.matches(".*\\b(give|receive|send|submit|deliver|entrega|enviar|presentar)\\b.*")) return Intent.RECIPIENT;
        if (COUNT.matcher(q).find()) return Intent.COUNT;
        if (q.matches(".*\\b(income limit|income threshold|eligible for|claimed as|qualify for|must .+ establish)\\b.*"))
            return Intent.CONDITION;
        return Intent.OTHER;
    }

    static Result find(String question, List<Passage> pages, List<HybridSearch.Hit> ranked) {
        var grid = GridAnswer.find(question, pages);
        if (grid != null) return grid;
        var structured = StructuredEvidence.find(question, pages);
        if (structured != null) return structured;
        String q = compact(question);
        Intent intent = classify(q);
        if (intent == Intent.OTHER) return new Result(intent, null, false);
        var query = new Query(intent, q, keywords(q), identifier(FORM, q), identifier(LINE, q));
        Map<String, Integer> ranks = new HashMap<>();
        for (int i = 0; i < ranked.size(); i++) ranks.put(ranked.get(i).source().key(), i + 1);
        List<Match> candidates = new ArrayList<>();
        for (var page : pages) {
            String normalized = compact(page.text() + " " + page.location());
            if (!query.form.isEmpty() && !normalized.contains(query.form)) continue;
            for (var raw : BREAK.split(page.text())) {
                String quote = raw.strip();
                if (quote.isBlank()) continue;
                double score = query.score(compact(quote));
                if (score > 0) {
                    // An exclusion bullet alone can reverse the meaning of the introductory clause.
                    if (intent == Intent.CONDITION && quote.matches("^[•▪■].*")) {
                        int start = Math.max(0, page.text().indexOf(quote) - 480);
                        int end = page.text().indexOf(quote) + quote.length();
                        String context = page.text().substring(start, end);
                        if (COUNTER.matcher(compact(context)).find()) quote = context;
                    }
                    double prior = 1.0 / ranks.getOrDefault(page.key(), 50);
                    candidates.add(new Match(page, quote, score + prior));
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(Match::score).reversed());
        if (candidates.isEmpty()) return new Result(intent, null, false);
        var best = candidates.getFirst();
        boolean conflict = candidates.stream().skip(1).anyMatch(other ->
                !other.page.documentId().equals(best.page.documentId()) && other.score >= best.score - 1
                        && !other.quote.equals(best.quote));
        return new Result(intent, best, conflict);
    }

    private record Query(Intent intent, String question, Set<String> terms, String form, String line) {
        double score(String text) {
            if (text.length() > 1100 || text.endsWith("?")) return 0;
            if (!line.isEmpty() && !Pattern.compile("\\b(?:line|linea)\\s+" + line + "\\b").matcher(text).find()) return 0;
            boolean valid = switch (intent) {
                case PERCENT -> PERCENT.matcher(text).find();
                case PHONE -> PHONE.matcher(text).find();
                case RECIPIENT -> RECIPIENT.matcher(text).find() && !text.matches(".*\\b(do not|don't|no envie)\\b.*");
                case SIGNER -> text.matches(".*\\b(sign|signed|firma|firmado)\\b.*");
                case CONDITION -> COUNTER.matcher(text).find();
                case COUNT -> matchesCount(text);
                default -> false;
            };
            if (!valid) return 0;
            var overlap = keywords(text);
            overlap.retainAll(terms);
            if (intent == Intent.RECIPIENT) {
                if (text.matches(".*\\b(form|formulario)\\b.*") && (form.isEmpty() || text.contains(form)
                        || text.contains("requester") || text.contains("solicitante"))) return 8 + overlap.size();
                return 0;
            }
            // A generic time unit or common form number cannot identify an unrelated benefit.
            if (line.isEmpty() && (overlap.isEmpty() || terms.size() >= 3 && overlap.size() < 2)) return 0;
            if (intent == Intent.COUNT && overlap.size() == 1 && terms.size() > 1) return 0;
            if (intent == Intent.SIGNER && !Collections.disjoint(terms, Set.of("estate","trust","corporation"))
                    && Collections.disjoint(overlap, Set.of("estate","trust","corporation"))) return 0;
            double score = overlap.size() * 2.0 + (line.isEmpty() ? 0 : 5);
            if (intent == Intent.PERCENT && question.contains("default") && text.contains("default")) score += 3;
            if (intent == Intent.SIGNER && text.contains("signed by")) score += 2;
            if (intent == Intent.COUNT) {
                // Prefer general requirements over special cases unless the question names the exception.
                if (question.contains("generally") && (text.contains("%") || text.contains("except"))) score -= 6;
                if (text.contains("at least")) score += 1;
                if (!question.contains("not ") && text.contains("there are not")) score -= 2;
            }
            return score - Math.min(1.5, text.length() / 450.0);
        }

        private boolean matchesCount(String text) {
            var count = COUNT.matcher(question);
            if (!count.find()) return false;
            // Match the source language without translating or rewriting the quote.
            String unit = switch (count.group(1).replaceFirst("s$", "")) {
                case "week" -> "(?:week|semana)";
                case "hour" -> "(?:hour|hora)";
                case "day" -> "(?:day|dia)";
                case "employee" -> "(?:employee|empleado)";
                case "month" -> "(?:month|mes|mese)";
                case "year" -> "(?:year|ano)";
                default -> throw new IllegalStateException("Unknown count unit");
            };
            return text.matches(".*\\b(?:[\\d,]+|one|two|three|four|five|six|seven|eight|nine|ten)"
                    + "\\s+(?:(?:calendar|business|working|or more|fulltime)\\s+)?" + unit + "s?\\b.*");
        }
    }

    private static String compact(String s) {
        return PolicyEvidence.normalize(s).replaceAll("(?<=[a-z])[‐‑–-](?=\\d)", "");
    }

    private static Set<String> keywords(String text) {
        var terms = PolicyEvidence.concepts(text);
        terms.removeAll(GENERIC);
        return terms;
    }

    private static String identifier(Pattern pattern, String question) {
        var match = pattern.matcher(question);
        return match.find() ? match.group(1) : "";
    }

    private FormEvidence() {}
}
