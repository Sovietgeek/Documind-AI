package com.documind.dto;

/**
 * Token usage and end-to-end provider latency for one chat request.
 *
 * <p>Token counts are provider-reported and may be {@code null} when the provider does
 * not return usage metadata.</p>
 */
public record ChatUsageResponse(
		Integer promptTokens,
		Integer completionTokens,
		Integer totalTokens,
		long latencyMs
) {
}
