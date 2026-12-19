package com.documind.controller;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CapabilitiesController {
	@GetMapping("/api/v1/capabilities")
	public Capabilities capabilities() {
		return new Capabilities(models.getIfAvailable() != null, provider, accounts);
	}

	private final ObjectProvider<ChatModel> models;
	private final String provider;
	private final boolean accounts;

	public CapabilitiesController(ObjectProvider<ChatModel> models,
			@Value("${documind.embedding.provider}") String provider,
			org.springframework.core.env.Environment environment) {
		this.accounts = !environment.matchesProfiles("demo");
		this.models = models;
		this.provider = provider;
	}

	public record Capabilities(boolean chat, String embedding, boolean accounts) {}
}
