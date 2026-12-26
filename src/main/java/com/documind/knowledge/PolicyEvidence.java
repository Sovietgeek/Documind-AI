package com.documind.knowledge;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Re-rank verbatim PDF sentences. Normalization belongs to search only, never to displayed quotes. */
final class PolicyEvidence {
    private static final Set<String> STOP = Set.of(
            "a","an","the","on","of","and","for","to","in","my","me","it","i","is","if","do","does","are",
            "you","your","what","when","who","which","how","many","much","long","must","should","give","have",
            "can","be","there","at","as","that","from","within","this","provided","required","generally",
            "el","la","los","las","en","de","por","un","una","se","mi","que","cual","cuanto","cuantos","con",
            "al","para","del","es","y","debo","tengo","aqui","le","quien","hay",
            "को","से","है","की","के","क्या","कितनी","कितना","कितने","में","पर","का","एक","होता","हैं","इस","लिए");
    private static final Map<String,String> ALIASES = vocabulary();
    private static final Pattern VALUE = Pattern.compile("\\d|[½¼¾]|\\b(one|two|three|four|five|six|seven|eight|nine|ten|weekly|monthly|daily|annually)\\b|साप्ताहिक|मासिक");
    private static final Pattern MONEY = Pattern.compile("[$€₹£]\\s*\\d|\\d+\\s*(dollars|pesos|euros|rupees)");
    private static final Pattern TIME = Pattern.compile("days?|weeks?|months?|years?|hours?|minutes?|dias?|semanas?|meses|horas?|घंटे|दिन");
    record Candidate(EvidenceAnswer.Claim claim, double score, boolean direct) {}

    // Shared concepts let a translated question find source-language evidence. Preserve names,
    // numbers and negations. Do not strip Devanagari vowel signs when folding Latin accents.
    private static Map<String,String> vocabulary() {
        Map<String,String> map = new HashMap<>();
        for (String group : List.of(
                "withhold withholding withheld", "retener retiene retencion", "payment payments pagos",
                "corporation corporations corporate", "sign signs signed signature", "requester recipient",
                "store stores stored storing", "eligible eligibility", "employee employees personal", "employer employers empresa empleador",
                "work works worked working", "request requests requested solicitada solicitado", "consecutive consecutivo",
                "pay pays paid pago paga भुगतान cost costs", "leave licencia",
                "notice notify notification aviso avisar", "second segunda segundo", "opinion opiniones",
                "care caregiver caring cuidar", "military militar servicemember", "diagnosis diagnostico",
                "minimum minimo न्यूनतम", "federal संघीय", "wage wages salario वेतन", "hour hours hora horas घंटा घंटे",
                "week weeks semanas semana", "day days dias dia", "month months meses", "miles mile millas",
                "rate दर tarifa", "income ingresos", "overtime ओवरटाइम", "tip tips tipped propinas",
                "credit credito", "cash efectivo", "phone telephone telefono", "same identical", "exact exactly")) {
            String[] words = group.split(" ");
            for (String word : words) map.put(word, words[0]);
        }
        return map;
    }

    static String normalize(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace("in a row", "consecutive"), Normalizer.Form.NFD)
                .replaceAll("[\\u0300-\\u036f]", "");
    }

    static Set<String> concepts(String text) {
        Set<String> terms = new HashSet<>();
        for (String word : normalize(text).split("[^\\p{L}\\p{M}\\d]+")) {
            if (!word.isBlank() && !STOP.contains(word)) terms.add(ALIASES.getOrDefault(word, word));
        }
        return terms;
    }

    static boolean ambiguous(String question) {
        String q = normalize(question).replaceAll("[¿?!.]", "").strip();
        return q.matches(".*\\b(it|that|this|them)\\s*$") && concepts(q).size() <= 3
                || q.matches("(what is|how much is) (the )?(rate|amount|penalty|deadline|limit|fee|cost)")
                || q.matches("cuanto (me pagan|cuesta|es)|cual es (la tarifa|el plazo)")
                || q.matches("(दर|राशि|समय सीमा) कितन[ाी] है");
    }

    static List<Candidate> rank(String question, List<EvidenceAnswer.Claim> choices) {
        String q = normalize(question);
        var query = concepts(q);
        if (query.isEmpty()) return List.of();
        var ranked = new ArrayList<Candidate>();
        for (var claim : choices) {
            if (!EvidenceVerifier.supports(question, claim.text())) continue;
            String text = normalize(claim.text());
            // Flattened diagrams often concatenate multiple branches without punctuation.
            // Prefer a complete prose sentence instead of citing contradictory paths together.
            if (text.length() > 300 && !text.matches(".*[.!?।。]$")) continue;
            var words = concepts(text);
            var shared = new HashSet<>(words);
            shared.retainAll(query);
            if (shared.isEmpty()) continue;
            boolean value = VALUE.matcher(text).find();
            boolean quantity = q.matches(".*(how many|how much|how long|cuantos|cuantas|कितन[ाीे]|percentage|porcentaje).*");
            boolean hasTime = TIME.matcher(text).find() && value;
            boolean time = q.startsWith("when ") || q.contains("how long") || q.contains("advance notice")
                    || quantity && TIME.matcher(q).find() && !q.contains("गुना");
            boolean amount = q.contains("how much") && !time || q.contains("salario") || q.contains("wage") || q.contains("वेतन") && q.contains("कितना");
            boolean typeMatches = (!quantity || value) && (!time || hasTime) && (!amount || MONEY.matcher(text).find())
                    && (!q.contains("गुना") || text.contains("गुना"))
                    && (!q.contains("telephone") || text.matches(".*\\d{3}[- )].*"));
            if (!typeMatches) continue;
            // Never infer a missing identifier, payout or penalty from a nearby general rule.
            if (List.of("account", "login", "url", "email", "telephone", "payout", "penalty", "fine",
                    "password", "dni", "खाते", "खाता").stream().anyMatch(t -> query.contains(t) && !words.contains(t))) continue;

            double coverage = (double) shared.size() / query.size();
            double score = 3 * coverage + shared.size() + 1.0 / claim.citation();
            // A short, specific phrase beats boilerplate that happens to mention the same topic.
            if (text.length() > 550) score -= 1;
            // Favor a matching unit and explicit qualifiers over similar dates or bare titles.
            for (String unit : List.of("day", "week", "hour", "month", "employee")) {
                if (shared.contains(unit) && value) score += 0.5;
            }
            if (q.contains("when ") && hasTime) score += 1;
            if (shared.contains("store") && text.contains("stored in ")) score += 1;
            if (q.contains("consecutive") && !words.contains("consecutive")) continue;
            if (q.contains("same ") && !words.contains("same")) continue;
            if (q.contains("who ") && query.contains("pay") && !words.contains("pay")) continue;
            if (q.startsWith("how many ")) {
                String unit = q.substring(9).split(" ")[0];
                if (!words.contains(ALIASES.getOrDefault(unit, unit))) continue;
            }
            if (shared.size() >= 2 && text.endsWith("?")) continue;
            boolean focus = shared.size() >= 2 && coverage >= 0.4;
            boolean direct = focus && text.length() <= 650 &&
                    (quantity || time || amount || coverage >= 0.72 || score >= 7);
            ranked.add(new Candidate(claim, score, direct));
        }
        ranked.sort(Comparator.comparingDouble(Candidate::score).reversed());
        return ranked;
    }

    static boolean confident(List<Candidate> candidates) {
        if (candidates.isEmpty() || !candidates.getFirst().direct()) return false;
        var top = candidates.getFirst();
        // A tie across files may indicate a genuine conflict. Leave it to the normal model path.
        return candidates.stream().skip(1).noneMatch(other -> other.score() >= top.score() - 0.15
                && !other.claim().text().equals(top.claim().text()));
    }

    private PolicyEvidence() {}
}
