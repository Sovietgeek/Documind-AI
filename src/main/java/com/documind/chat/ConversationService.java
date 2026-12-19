package com.documind.chat;

import com.documind.dto.ChatMessageResponse;
import com.documind.dto.ConversationResponse;
import com.documind.dto.PageResponse;
import com.documind.entity.Conversation;
import com.documind.entity.Document;
import com.documind.entity.DocumentStatus;
import com.documind.entity.Message;
import com.documind.entity.MessageCitation;
import com.documind.entity.User;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.ConversationNotFoundException;
import com.documind.exception.DocumentNotFoundException;
import com.documind.exception.DocumentNotIndexedException;
import com.documind.exception.InvalidRequestException;
import com.documind.repository.ConversationRepository;
import com.documind.repository.DocumentRepository;
import com.documind.repository.MessageCitationRepository;
import com.documind.repository.MessageRepository;
import com.documind.security.CurrentUserProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Reads and creates document-scoped chat sessions.
 *
 * <p>Every lookup is scoped by the current user. A conversation ID that belongs to
 * another user is reported as not found rather than revealing its existence.</p>
 */
@Service
public class ConversationService {

	private final ConversationRepository conversationRepository;
	private final MessageRepository messageRepository;
	private final MessageCitationRepository citationRepository;
	private final DocumentRepository documentRepository;
	private final CurrentUserProvider currentUserProvider;

	public ConversationService(ConversationRepository conversationRepository,
			MessageRepository messageRepository,
			MessageCitationRepository citationRepository,
			DocumentRepository documentRepository,
			CurrentUserProvider currentUserProvider) {
		this.conversationRepository = conversationRepository;
		this.messageRepository = messageRepository;
		this.citationRepository = citationRepository;
		this.documentRepository = documentRepository;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional
	public ConversationResponse create(Long documentId, String requestedTitle) {
		User owner = currentUserProvider.currentUser();
		Document document = documentRepository.findByIdAndOwnerId(documentId, owner.getId())
				.orElseThrow(() -> new DocumentNotFoundException(documentId));
		if (document.getStatus() != DocumentStatus.INDEXED) {
			throw new DocumentNotIndexedException(documentId, document.getStatus());
		}
		if (requestedTitle != null
				&& requestedTitle.strip().length() > ConversationTitles.MAX_LENGTH) {
			throw new InvalidRequestException(ApiErrorCode.INVALID_REQUEST,
					"The conversation title must be at most "
							+ ConversationTitles.MAX_LENGTH + " characters.");
		}
		String title = ConversationTitles.fromRequest(
				requestedTitle, document.getOriginalFilename());
		Conversation conversation = conversationRepository.save(
				new Conversation(owner, document, title));
		return ConversationResponse.from(conversation);
	}

	@Transactional(readOnly = true)
	public PageResponse<ConversationResponse> list(Pageable pageable) {
		User owner = currentUserProvider.currentUser();
		Page<ConversationResponse> conversations = conversationRepository
				.findAllByOwnerId(owner.getId(), pageable)
				.map(ConversationResponse::from);
		return PageResponse.from(conversations);
	}

	@Transactional(readOnly = true)
	public PageResponse<ConversationResponse> listByDocument(Long documentId,
			Pageable pageable) {
		User owner = currentUserProvider.currentUser();
		documentRepository.findByIdAndOwnerId(documentId, owner.getId())
				.orElseThrow(() -> new DocumentNotFoundException(documentId));
		Page<ConversationResponse> conversations = conversationRepository
				.findAllByOwnerIdAndDocumentId(owner.getId(), documentId, pageable)
				.map(ConversationResponse::from);
		return PageResponse.from(conversations);
	}

	@Transactional(readOnly = true)
	public ConversationResponse get(Long conversationId) {
		return ConversationResponse.from(requireOwned(conversationId));
	}

	/**
	 * Validates ownership and loads the document link for the chat service. The
	 * returned entity is detached after the transaction but only its ID is used.
	 */
	@Transactional(readOnly = true)
	public Conversation requireOwned(Long conversationId) {
		User owner = currentUserProvider.currentUser();
		return conversationRepository.findOwnedWithDocument(conversationId, owner.getId())
				.orElseThrow(() -> new ConversationNotFoundException(conversationId));
	}

	@Transactional(readOnly = true)
	public PageResponse<ChatMessageResponse> messages(Long conversationId,
			Pageable pageable) {
		requireOwned(conversationId);
		Page<Message> messages = messageRepository
				.findAllByConversationId(conversationId, pageable);
		Map<Long, List<MessageCitation>> citationsByMessage = citationsByMessage(messages);
		Page<ChatMessageResponse> mapped = messages.map(message ->
				ChatMessageResponse.from(message,
						citationsByMessage.getOrDefault(message.getId(), List.of())));
		return PageResponse.from(mapped);
	}

	private Map<Long, List<MessageCitation>> citationsByMessage(Page<Message> messages) {
		List<Long> messageIds = messages.getContent().stream()
				.map(Message::getId)
				.toList();
		if (messageIds.isEmpty()) {
			return Map.of();
		}
		return citationRepository.findAllForMessages(messageIds)
				.stream()
				.collect(Collectors.groupingBy(
						citation -> citation.getMessage().getId(),
						LinkedHashMap::new,
						Collectors.toList()));
	}
}
