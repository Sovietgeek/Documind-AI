package com.documind.chat;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AnswerCitationValidatorTest {
	private final AnswerCitationValidator validator = new AnswerCitationValidator();

	@Test
	void rejectsUncitedClaims() {
		var answer = validator.validate("It expires in June.", 2);
		assertThat(answer.grounded()).isFalse();
		assertThat(answer.answer()).isEqualTo(RagPromptBuilder.NO_ANSWER_MESSAGE);
	}

	@Test
	void countsDistinctSourcesAndDropsInvalidMarkers() {
		var answer = validator.validate("A [1][1][0][99999999999999999].", 1);
		assertThat(answer.validReferenceCount()).isOne();
		assertThat(answer.removedReferenceCount()).isEqualTo(2);
		assertThat(answer.answer()).isEqualTo("A [1][1].");
	}
}
