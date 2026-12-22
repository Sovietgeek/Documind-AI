package com.documind.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class HybridSearchTest {
    private final List<Passage> corpus = List.of(
            new Passage("a", "Controller.java", "registerUser POST /users"),
            new Passage("b", "README", "create account"),
            new Passage("c", "policy", "delete account"));

    @Test
    void allowsDirectExcerptsOnlyForSupportedQuestionTypes() {
        assertThat(SentenceRanker.directAnswer("How long is the trial period?", "The trial period is 7 days.")).isTrue();
        assertThat(SentenceRanker.directAnswer("Who must sign invoices?", "Managers must sign invoices.")).isTrue();
        assertThat(SentenceRanker.directAnswer("Are bags allowed?", "Bags are not allowed.")).isTrue();
        assertThat(SentenceRanker.directAnswer("Who approves travel?", "Travel is reimbursed.")).isFalse();
        assertThat(SentenceRanker.directAnswer("How many days of paid leave?", "Paid leave starts on day 2.")).isFalse();
        assertThat(SentenceRanker.directAnswer("How long is the trial period?", "The trial period costs $7.")).isFalse();
    }

    @Test
    void rerankingMovesSpecificSentencesWithoutChangingCitations() {
        var generic = new EvidenceAnswer.Claim(1, "Page numbers are preserved.");
        var specific = new EvidenceAnswer.Claim(4, "Uploads are validated by size.");
        assertThat(SentenceRanker.order(List.of(generic, specific), "How are uploads validated?"))
                .containsExactly(specific, generic);
        assertThat(SentenceRanker.strongMatch("How are uploads validated?", specific.text())).isTrue();
        assertThat(SentenceRanker.strongMatch("Maximum upload size?", specific.text())).isFalse();
    }

    @Test
    void secondPassRequiresARealAnswerSpan() {
        String source = "Uploads are validated by extension and header.";
        String question = "How are uploads validated?";
        assertThat(SentenceRanker.supports(question, source, "by extension")).isTrue();
        assertThat(SentenceRanker.supports(question, source, "validated")).isFalse();
        assertThat(SentenceRanker.supports(question, source, "by signature")).isFalse();
        assertThat(SentenceRanker.supports(question, source, "NONE")).isFalse();
        assertThat(SentenceRanker.supports("What is the maximum?", source, "header")).isFalse();
    }

    @Test
    void fusesRanksInsteadOfAddingIncompatibleScores() {
        var hits = HybridSearch.search("register user", corpus, Map.of("a", 0.7, "b", 0.8, "c", -0.1));
        assertThat(hits).hasSize(2);
        var first = hits.getFirst();
        assertThat(first.source().key()).isEqualTo("a");
        assertThat(first.lexicalRank()).isOne();
        assertThat(first.vectorRank()).isEqualTo(2);
        assertThat(first.score()).isCloseTo(1.0 / 61 + 1.0 / 62, within(1e-9));
    }

    @Test
    void lexicalOnlyCanAbstainAndCosineIsLengthInvariant() {
        assertThat(HybridSearch.search("shipping costs", corpus, Map.of())).isEmpty();
        assertThat(HybridSearch.cosine(new float[]{2, 0}, new float[]{1, 0})).isOne();
        assertThat(HybridSearch.cosine(new float[]{0, 1}, new float[]{1, 0})).isZero();
    }

    @Test
    void rejectsSingleWordMatchesAndDropsWeakerSecondaryClaims() {
        var choices = List.of(
                new EvidenceAnswer.Claim(1, "Page text and token counts."),
                new EvidenceAnswer.Claim(2, "Text is extracted page by page and stored in MySQL."),
                new EvidenceAnswer.Claim(3, "Phase 3 stores dimensions and vector hashes."));
        assertThat(EvidenceAnswer.validate("3", choices, "What is the vector dimension count?")).isEmpty();
        assertThat(EvidenceAnswer.validate("1,2", choices, "Where is the extracted page text stored?"))
                .containsExactly(choices.get(1));
        assertThat(EvidenceAnswer.validate("2,1", choices, "Where is the extracted page text stored?"))
                .containsExactly(choices.get(1));
    }

    @Test
    void rejectsInventedIdsAndIrrelevantSelections() {
        var choices = List.of(new EvidenceAnswer.Claim(2, "POST /users"),
                new EvidenceAnswer.Claim(1, "Storage is MySQL"));
        for (var answer : List.of("0", "1,99", "2", "1 and some invented text")) {
            assertThat(EvidenceAnswer.validate(answer, choices, "POST users")).isEmpty();
        }
        assertThat(EvidenceAnswer.validate("1", choices, "POST users")).containsExactly(choices.getFirst());
    }
}
