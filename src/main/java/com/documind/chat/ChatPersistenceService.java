package com.documind.chat;

import com.documind.dto.ChatCitationResponse;
import com.documind.dto.ChatUsageResponse;
import com.documind.entity.Conversation;
import com.documind.entity.Document;
import com.documind.entity.DocumentChunk;
import com.documind.entity.DocumentStatus;
import com.documind.entity.Message;
import com.documind.entity.MessageCitation;
import com.documind.entity.MessageRole;
import com.documind.entity.MessageStatus;
import com.documind.entity.User;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.ConversationNotFoundException;
import com.documind.exception.DocumentNotFoundException;
import com.documind.exception.DocumentNotIndexedException;
import com.documind.exception.InvalidRequestException;
import com.documind.repository.ConversationRepository;
import com.documind.repository.DocumentChunkRepository;
import com.documind.repository.DocumentRepository;
import com.documind.repository.MessageRepository;
import com.documind.security.CurrentUserProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Persists one completed question/answer exchange.
 *
 * <p>The model call happens before this service is invoked, so no database transaction
 * is held open during provider I/O. The user message, assistant message, and citation
 * snapshots are saved atomically. Failed model calls are not recorded as completed
 * history.</p>
 */
@Service
public class ChatPersistenceService {

	private final ConversationRepository conversationRepository;
	private final MessageRepository messageRepository;
	private final DocumentChunkRepository chunkRepository;
	private final DocumentRepository documentRepository;
	private final CurrentUserProvider currentUserProvider;

	public ChatPersistenceService(ConversationRepository conversationRepository,
			MessageRepository messageRepository,
			DocumentChunkRepository chunkRepository,
			DocumentRepository documentRepository,
			CurrentUserProvider currentUserProvider) {
		this.conversationRepository = conversationRepository;
		this.messageRepository = messageRepository;
		this.chunkRepository = chunkRepository;
		this.documentRepository = documentRepository;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional
	public SavedExchange saveExchange(Long conversationId, Long documentId,
			ChatExchangeDraft draft) {
		User owner = currentUserProvider.currentUser();
		Conversation conversation = resolveConversation(conversationId, documentId, owner,
				draft.question());

		Message userMessage = messageRepository.save(new Message(
				conversation,
				MessageRole.USER,
				draft.question(),
				MessageStatus.COMPLETED,
				null,
				null,
				null,
				null));

		ChatUsageResponse usage = draft.usage();
		Message assistantMessage = new Message(
				conversation,
				MessageRole.ASSISTANT,
				draft.answer(),
				MessageStatus.COMPLETED,
				draft.model(),
				usage == null ? null : usage.promptTokens(),
				usage == null ? null : usage.completionTokens(),
				usage == null ? null : latency(usage));
		for (ChatCitationResponse citation : draft.citations()) {
			assistantMessage.addCitation(toCitation(citation));
		}
		Message savedAssistant = messageRepository.save(assistantMessage);

		conversation.recordActivity();
		conversationRepository.save(conversation);

		return new SavedExchange(
				conversation.getId(),
				userMessage.getId(),
				savedAssistant.getId());
	}

	private Conversation resolveConversation(Long conversationId, Long documentId, User owner,
			String question) {
		if (conversationId != null) {
			Conversation conversation = conversationRepository
					.findOwnedWithDocument(conversationId, owner.getId())
					.orElseThrow(() -> new ConversationNotFoundException(conversationId));
			if (conversation.getDocument() == null
					|| !Objects.equals(conversation.getDocument().getId(), documentId)) {
				throw new InvalidRequestException(ApiErrorCode.INVALID_CONVERSATION,
						"Conversation " + conversationId
								+ " belongs to a different document.");
			}
			return conversation;
		}

		Document document = documentRepository.findByIdAndOwnerId(documentId, owner.getId())
				.orElseThrow(() -> new DocumentNotFoundException(documentId));
		if (document.getStatus() != DocumentStatus.INDEXED) {
			throw new DocumentNotIndexedException(documentId, document.getStatus());
		}
		return conversationRepository.save(new Conversation(
				owner,
				document,
				ConversationTitles.fromQuestion(question)));
	}

	private MessageCitation toCitation(ChatCitationResponse citation) {
		DocumentChunk chunk = citation.chunkId() == null
				? null
				: chunkRepository.getReferenceById(citation.chunkId());
		Document document = citation.documentId() == null
				? null
				: documentRepository.getReferenceById(citation.documentId());
		return new MessageCitation(
				chunk,
				document,
				citation.documentName(),
				citation.pageNumber(),
				citation.chunkIndex(),
				citation.rank(),
				BigDecimal.valueOf(citation.score()).setScale(6, RoundingMode.HALF_UP),
				citation.snippet(),
				citation.cited(),
				citation.pointId(),
				null);
	}

	private int latency(ChatUsageResponse usage) {
		return (int) Math.min(Integer.MAX_VALUE, usage.latencyMs());
	}

	public record SavedExchange(
			Long conversationId,
			Long userMessageId,
			Long assistantMessageId
	) {
	}
}
