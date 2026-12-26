package com.documind.chunking;

import com.documind.config.ChunkingProperties;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.ChunkingException;
import com.documind.util.Hashing;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Splits extracted page text into token-bounded, overlapping chunks.
 *
 * <p>Each page is split independently. This preserves an exact 1-based page
 * number for every chunk and prevents citations from spanning multiple pages.
 * The chunk index is global and 0-based within the document.</p>
 */
@Service
public class ChunkingService {

	private final ChunkingProperties properties;
	private final TokenCounter tokenCounter;
	private final TokenTextSplitter splitter;

	public ChunkingService(ChunkingProperties properties, TokenCounter tokenCounter) {
		this.properties = properties;
		this.tokenCounter = tokenCounter;
		this.splitter = TokenTextSplitter.builder()
				.withEncodingType(tokenCounter.encodingType())
				.withChunkSize(properties.chunkSizeTokens())
				.withChunkOverlap(properties.overlapTokens())
				.withMinChunkSizeChars(properties.minChunkSizeChars())
				// Apply the length policy below so Spring does not silently discard short facts.
				.withMinChunkLengthToEmbed(0)
				.withMaxNumChunks(properties.maxChunksPerDocument())
				.withKeepSeparator(true)
				.build();
	}

	// Retain compact statements and labelled values, but skip isolated page numbers and headings.
	private static boolean shortFact(String text) {
		if (text.matches("(?i)(?:page|p\\.)\\s*\\d+(?:\\s*(?:/|of)\\s*\\d+)?")) return false;
		return text.matches("(?is).*\\p{L}.*\\s+.*\\p{L}.*[.!?。]$")
				|| text.matches("(?is).*\\p{L}.*\\d.*")
				|| text.matches("(?is).*\\p{L}.*:\\s*\\S+.*");
	}

	public List<ChunkDraft> chunk(List<PageText> pages) {
		List<ChunkDraft> chunks = new ArrayList<>();

		for (PageText page : pages) {
			if (page.content() == null || page.content().isBlank()) {
				continue;
			}

			Document pageDocument = new Document(
					page.content(),
					Map.of("pageNumber", page.pageNumber()));

			for (Document split : splitter.apply(List.of(pageDocument))) {
				String content = split.getText() == null ? "" : split.getText().strip();
				if (content.isBlank() || (content.length() < properties.minChunkLengthToEmbed()
						&& !shortFact(content))) {
					continue;
				}
				if (chunks.size() >= properties.maxChunksPerDocument()) {
					throw new ChunkingException(ApiErrorCode.DOCUMENT_TOO_MANY_CHUNKS,
							"The document exceeds the " + properties.maxChunksPerDocument()
									+ " chunk limit.");
				}

				chunks.add(new ChunkDraft(
						chunks.size(),
						page.pageNumber(),
						content,
						tokenCounter.count(content),
						content.length(),
						Hashing.sha256Hex(content.getBytes(StandardCharsets.UTF_8)),
						UUID.randomUUID().toString()));
			}
		}

		if (chunks.isEmpty()) {
			throw new ChunkingException(ApiErrorCode.DOCUMENT_NO_CHUNKS,
					"No usable text chunks were produced from the document.");
		}
		return List.copyOf(chunks);
	}

	/**
	 * Page text with its original 1-based PDF page number.
	 */
	public record PageText(int pageNumber, String content) {
	}
}
