package com.documind.chat;

import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates source markers in a model answer against the sources actually included in
 * the prompt.
 *
 * <p>The model can only emit a citation marker; it cannot create source metadata.
 * Markers outside {@code 1..sourceCount} are stripped and counted. If no valid marker
 * remains, the answer is treated as ungrounded: the fixed no-answer message is returned
 * instead of an uncited claim. This is reference integrity, not a proof that the cited
 * chunk semantically entails every sentence.</p>
 */
@Component
public class AnswerCitationValidator {

	private static final Pattern REFERENCE = Pattern.compile("\\[(\\d+)]");

	public ValidatedAnswer validate(String rawAnswer, int sourceCount) {
		String answer = rawAnswer == null ? "" : rawAnswer.strip();
		if (answer.contains(RagPromptBuilder.NO_ANSWER_SENTINEL)
				|| answer.equalsIgnoreCase(RagPromptBuilder.NO_ANSWER_MESSAGE)) {
			return ValidatedAnswer.noEvidence();
		}

		Matcher matcher = REFERENCE.matcher(answer);
		StringBuilder cleaned = new StringBuilder();
		Set<Integer> citedRanks = new HashSet<>();
		int removed = 0;
		int last = 0;
		while (matcher.find()) {
			cleaned.append(answer, last, matcher.start());
			int rank = matcher.group(1).length() > 3 ? 0 : Integer.parseInt(matcher.group(1));
			if (rank >= 1 && rank <= sourceCount) {
				cleaned.append(matcher.group());
				citedRanks.add(rank);
			}
			else {
				removed++;
			}
			last = matcher.end();
		}
		cleaned.append(answer.substring(last));

		String normalized = cleanup(cleaned.toString());
		if (citedRanks.isEmpty() || normalized.isBlank()) {
			return new ValidatedAnswer(
					RagPromptBuilder.NO_ANSWER_MESSAGE,
					false,
					false,
					Set.of(),
					0,
					removed);
		}
		return new ValidatedAnswer(
				normalized,
				false,
				true,
				Set.copyOf(citedRanks),
				citedRanks.size(),
				removed);
	}

	private String cleanup(String text) {
		return text
				.replaceAll("[ \\t]{2,}", " ")
				.replaceAll(" +([.,;:!?])", "$1")
				.strip();
	}

	/**
	 * Result of validating one model answer.
	 *
	 * @param answer               safe answer text; fixed no-answer text when not grounded
	 * @param insufficient         model explicitly reported insufficient evidence
	 * @param grounded             answer cites at least one supplied source
	 * @param citedRanks           distinct valid source ranks
	 * @param validReferenceCount  distinct valid source ranks
	 * @param removedReferenceCount invalid markers stripped from the answer
	 */
	public record ValidatedAnswer(
			String answer,
			boolean insufficient,
			boolean grounded,
			Set<Integer> citedRanks,
			int validReferenceCount,
			int removedReferenceCount
	) {

		static ValidatedAnswer noEvidence() {
			return new ValidatedAnswer(
					RagPromptBuilder.NO_ANSWER_MESSAGE,
					true,
					false,
					Set.of(),
					0,
					0);
		}
	}
}
