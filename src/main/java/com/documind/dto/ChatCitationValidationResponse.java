package com.documind.dto;

/**
 * Deterministic citation checks performed on the model answer.
 *
 * @param validReferenceCount    distinct source ranks that exist in the prompt
 * @param removedReferenceCount  out-of-range or zero source markers removed from the answer
 * @param answerGrounded         true only when the returned answer cites at least one
 *                               source that was actually included in the prompt
 */
public record ChatCitationValidationResponse(
		int validReferenceCount,
		int removedReferenceCount,
		boolean answerGrounded
) {
}
