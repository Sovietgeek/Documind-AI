package com.documind.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

/**
 * One user or assistant turn in a conversation.
 *
 * <p>Provider usage is stored per assistant message so conversation history can show
 * what a past answer cost without re-calling the model.</p>
 */
@Entity
@Table(name = "messages")
public class Message extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "conversation_id", nullable = false)
	private Conversation conversation;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MessageRole role;

	@Lob
	@Column(nullable = false, columnDefinition = "LONGTEXT")
	private String content;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MessageStatus status;

	@Column(length = 100)
	private String model;

	@Column(name = "prompt_tokens")
	private Integer promptTokens;

	@Column(name = "completion_tokens")
	private Integer completionTokens;

	@Column(name = "latency_ms")
	private Integer latencyMs;

	@OneToMany(mappedBy = "message", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<MessageCitation> citations = new ArrayList<>();

	protected Message() {
	}

	public Message(Conversation conversation, MessageRole role, String content,
			MessageStatus status, String model, Integer promptTokens,
			Integer completionTokens, Integer latencyMs) {
		if (conversation == null) {
			throw new IllegalArgumentException("A message needs a conversation.");
		}
		if (role == null || status == null) {
			throw new IllegalArgumentException("A message needs a role and a status.");
		}
		if (content == null || content.isBlank()) {
			throw new IllegalArgumentException("Message content cannot be blank.");
		}
		this.conversation = conversation;
		this.role = role;
		this.content = content;
		this.status = status;
		this.model = model;
		this.promptTokens = promptTokens;
		this.completionTokens = completionTokens;
		this.latencyMs = latencyMs;
	}

	public void addCitation(MessageCitation citation) {
		if (citation == null) {
			return;
		}
		citations.add(citation);
		citation.setMessage(this);
	}

	public Conversation getConversation() {
		return conversation;
	}

	public MessageRole getRole() {
		return role;
	}

	public String getContent() {
		return content;
	}

	public MessageStatus getStatus() {
		return status;
	}

	public String getModel() {
		return model;
	}

	public Integer getPromptTokens() {
		return promptTokens;
	}

	public Integer getCompletionTokens() {
		return completionTokens;
	}

	public Integer getLatencyMs() {
		return latencyMs;
	}

	public List<MessageCitation> getCitations() {
		return citations;
	}
}
