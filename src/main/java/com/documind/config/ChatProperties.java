package com.documind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * RAG prompt, provider, and chat limits.
 *
 * <p>The context budget is measured with the same tokenizer used for chunking. It is an
 * application-level guard against oversized prompts; the provider's own context window
 * remains the hard limit. The request timeout is enforced by the application even when
 * the provider client has its own timeout, so a stalled call cannot hold a request
 * thread forever.</p>
 */
@ConfigurationProperties(prefix = "documind.chat")
public record ChatProperties(
		int maxContextTokens,
		Duration requestTimeout,
		int maxOutputTokens,
		boolean extractive
) {
	public ChatProperties(int maxContextTokens, Duration requestTimeout, int maxOutputTokens) {
		this(maxContextTokens, requestTimeout, maxOutputTokens, false);
	}

	@org.springframework.boot.context.properties.bind.ConstructorBinding
	public ChatProperties {
		if (maxContextTokens < 1) {
			throw new IllegalArgumentException("documind.chat.max-context-tokens must be positive.");
		}
		if (maxContextTokens > 100_000) {
			throw new IllegalArgumentException(
					"documind.chat.max-context-tokens is unreasonably large.");
		}
		if (requestTimeout == null || requestTimeout.isZero() || requestTimeout.isNegative()) {
			throw new IllegalArgumentException("documind.chat.request-timeout must be positive.");
		}
		if (requestTimeout.compareTo(Duration.ofMinutes(5)) > 0) {
			throw new IllegalArgumentException(
					"documind.chat.request-timeout must be at most five minutes.");
		}
		if (maxOutputTokens < 1 || maxOutputTokens > 100_000) {
			throw new IllegalArgumentException(
					"documind.chat.max-output-tokens must be between 1 and 100000.");
		}
	}
}
