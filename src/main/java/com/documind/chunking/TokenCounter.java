package com.documind.chunking;

import com.documind.config.ChunkingProperties;
import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import org.springframework.stereotype.Component;

/**
 * Token counting using the same tokenizer family used by the chunk splitter.
 */
@Component
public class TokenCounter {

	private final Encoding encoding;

	public TokenCounter(ChunkingProperties properties) {
		EncodingType encodingType = EncodingType.fromName(properties.encoding())
				.orElseThrow(() -> new IllegalArgumentException(
						"Unsupported chunk encoding: " + properties.encoding()));
		this.encoding = Encodings.newLazyEncodingRegistry().getEncoding(encodingType);
	}

	public int count(String text) {
		return encoding.countTokens(text);
	}

	public EncodingType encodingType() {
		return EncodingType.fromName(encoding.getName())
				.orElseThrow(() -> new IllegalStateException("Unknown encoding: " + encoding.getName()));
	}
}
