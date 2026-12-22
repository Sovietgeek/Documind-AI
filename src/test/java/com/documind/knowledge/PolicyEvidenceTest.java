package com.documind.knowledge;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PolicyEvidenceTest {
    @Test
    void asksForMissingScopeWithoutBlockingSpecificQuestions() {
        assertTrue(PolicyEvidence.ambiguous("Who signs it?"));
        assertTrue(PolicyEvidence.ambiguous("¿Cuánto cuesta?"));
        assertTrue(PolicyEvidence.ambiguous("राशि कितनी है?"));
        assertFalse(PolicyEvidence.ambiguous("When will the insurance policy renew?"));
    }

    @Test
    void keepsHindiMarksAndReturnsTheOriginalSentence() {
        String quote = "एक दिन में आठ घंटे से अधिक काम करने पर वेतन मिलेगा।";
        assertTrue(HybridSearch.terms(quote).contains("घंटे"));
        var ranked = PolicyEvidence.rank("काम करने पर वेतन मिलेगा?", List.of(new EvidenceAnswer.Claim(3, quote)));
        assertEquals(quote, ranked.getFirst().claim().text());
        assertEquals(3, ranked.getFirst().claim().citation());
    }

    @Test
    void neverUseABareAmountForUnrelatedQuestions() {
        var quote = new EvidenceAnswer.Claim(1, "A permit costs $12.");
        assertFalse(PolicyEvidence.confident(PolicyEvidence.rank("How much is the permit fine?", List.of(quote))));
        assertFalse(PolicyEvidence.confident(PolicyEvidence.rank("How many months is the permit valid?", List.of(quote))));
    }

    @Test
    void preferStorageEvidenceOverAnEndpointWithSharedWords() {
        var proof = new EvidenceAnswer.Claim(1, "Text is extracted page by page and stored in MySQL.");
        var instructions = new EvidenceAnswer.Claim(2, "Open the endpoint to inspect page text.");
        var candidates = PolicyEvidence.rank("Which database stores the extracted page text?", List.of(instructions, proof));
        assertTrue(PolicyEvidence.confident(candidates));
        assertEquals(proof, candidates.getFirst().claim());
    }

    @Test
    void recognizesEquivalentUnitsAcrossLanguages() {
        var claim = new EvidenceAnswer.Claim(2, "La licencia es de 8 semanas.");
        assertTrue(PolicyEvidence.confident(PolicyEvidence.rank("How many weeks of leave?", List.of(claim))));
    }
}
