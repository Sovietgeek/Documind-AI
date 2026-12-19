package com.documind.config;

import com.knuddels.jtokkit.api.EncodingType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Locale;

/**
 * Token-aware chunking configuration.
 *
 * <p>Chunk size and overlap are measured in tokens with the configured tokenizer.
 * The defaults target roughly 800-token chunks with 100 tokens of overlap.</p>
 */
@ConfigurationProperties(prefix = "documind.chunking")
public record ChunkingProperties(
		int chunkSizeTokens,
		int overlapTokens,
		int minChunkSizeChars,
		int minChunkLengthToEmbed,
		int maxChunksPerDocument,
		String encoding
) {

	public ChunkingProperties {
		if (chunkSizeTokens < 1) {
			throw new IllegalArgumentException("documind.chunking.chunk-size-tokens must be positive.");
		}
		if (overlapTokens < 0 || overlapTokens >= chunkSizeTokens) {
			throw new IllegalArgumentException(
					"documind.chunking.overlap-tokens must be zero or greater and smaller than chunk-size-tokens.");
		}
		if (minChunkSizeChars < 0) {
			throw new IllegalArgumentException("documind.chunking.min-chunk-size-chars cannot be negative.");
		}
		if (minChunkLengthToEmbed < 0) {
			throw new IllegalArgumentException("documind.chunking.min-chunk-length-to-embed cannot be negative.");
		}
		if (maxChunksPerDocument < 1) {
			throw new IllegalArgumentException("documind.chunking.max-chunks-per-document must be positive.");
		}

		String requestedEncoding = encoding;
		String normalizedEncoding = requestedEncoding == null || requestedEncoding.isBlank()
				? EncodingType.CL100K_BASE.getName()
				: requestedEncoding.trim().toLowerCase(Locale.ROOT);
		EncodingType encodingType = EncodingType.fromName(normalizedEncoding)
				.orElseThrow(() -> new IllegalArgumentException(
						"Unsupported documind.chunking.encoding: " + requestedEncoding
								+ ". Supported values: cl100k_base, p50k_base, p50k_edit, "
								+ "r50k_base, o200k_base."));
		encoding = encodingType.getName();
	}
}
