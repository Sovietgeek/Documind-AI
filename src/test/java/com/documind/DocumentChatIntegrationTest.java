package com.documind;

import com.documind.chat.RagPromptBuilder;
import com.documind.security.CurrentUserProvider;
import com.documind.support.SamplePdfFactory;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end grounded answer test with a mocked language model.
 *
 * <p>The upload, chunking, embedding, Qdrant retrieval, prompt construction, and HTTP
 * layers are real. Only the provider call is mocked, so the test verifies that retrieved
 * document text reaches the model and that citations come back through the API.</p>
 */
@org.springframework.test.context.ActiveProfiles("demo")
@SpringBootTest(properties = {
		"documind.documents.max-file-size=100KB",
		"documind.chunking.chunk-size-tokens=50",
		"documind.chunking.overlap-tokens=10",
		"documind.chunking.min-chunk-size-chars=0",
		"documind.chunking.min-chunk-length-to-embed=1",
		"documind.embedding.collection-name=documind_chunks_test_v1",
		"documind.retrieval.similarity-threshold=0.95",
		"documind.chat.request-timeout=2s"
})
@AutoConfigureMockMvc
@Transactional
class DocumentChatIntegrationTest {

	private static final Path STORAGE_ROOT = createStorageRoot();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private VectorStore vectorStore;

	@Autowired
	private CurrentUserProvider currentUserProvider;

	@MockitoBean
	private ChatModel chatModel;

	@DynamicPropertySource
	static void storageProperties(DynamicPropertyRegistry registry) {
		registry.add("documind.storage.root", () -> STORAGE_ROOT.toString());
	}

	@AfterEach
	void removeTestVectors() {
		try {
			Long userId = currentUserProvider.currentUser().getId();
			vectorStore.delete(new FilterExpressionBuilder()
					.eq("userId", userId.toString()).build());
		}
		catch (RuntimeException ignored) {
			// Do not hide the actual test failure if Qdrant is already unavailable.
		}
	}

	@AfterAll
	static void removeStorage() throws IOException {
		try (Stream<Path> paths = Files.walk(STORAGE_ROOT)) {
			paths.sorted(Comparator.reverseOrder()).forEach(path -> {
				try {
					Files.deleteIfExists(path);
				}
				catch (IOException ignored) {
					// Best-effort cleanup of test files.
				}
			});
		}
	}

	@Test
	void answersWithRetrievedContextAndCitations() throws Exception {
		String text = "The notice period is thirty days " + UUID.randomUUID();
		long documentId = upload(SamplePdfFactory.createPdf(text), "chat.pdf");

		given(chatModel.getOptions()).willReturn(ChatOptions.builder().build());
		given(chatModel.call(any(Prompt.class)))
				.willReturn(response("The notice period is thirty days [1]."));

		var exchange = mockMvc.perform(post("/api/v1/documents/{id}/ask", documentId)
						.contentType("application/json")
						.content("{\"question\":\"" + text + "\",\"topK\":3}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.documentId").value(documentId))
				.andExpect(jsonPath("$.answered").value(true))
				.andExpect(jsonPath("$.answer", containsString("[1]")))
				.andExpect(jsonPath("$.citations[0].rank").value(1))
				.andExpect(jsonPath("$.citations[0].documentName").value("chat.pdf"))
				.andExpect(jsonPath("$.citations[0].pageNumber").value(1))
				.andExpect(jsonPath("$.citations[0].cited").value(true))
				.andExpect(jsonPath("$.usage.totalTokens").value(120))
				.andExpect(jsonPath("$.model").value("mock-model"))
				.andExpect(jsonPath("$.retrieval.resultCount").value(1))
				.andExpect(jsonPath("$.retrieval.includedChunkCount").value(1))
				.andReturn();
		Number thread = JsonPath.read(exchange.getResponse().getContentAsString(), "$.conversationId");
		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
						"/api/v1/conversations/{id}/messages", thread))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].content").value(text))
				.andExpect(jsonPath("$.content[1].citations[0].documentName").value("chat.pdf"));

		ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
		then(chatModel).should().call(promptCaptor.capture());
		Prompt prompt = promptCaptor.getValue();
		assertThat(prompt.getInstructions().get(1).getText())
				.contains(text)
				.contains("[SOURCE 1]")
				.contains("chat.pdf");
	}

	@Test
	void skipsTheModelWhenNothingClearsTheSimilarityThreshold() throws Exception {
		String text = "The notice period is thirty days " + UUID.randomUUID();
		long documentId = upload(SamplePdfFactory.createPdf(text), "chat-empty.pdf");

		mockMvc.perform(post("/api/v1/documents/{id}/ask", documentId)
						.contentType("application/json")
						.content("{\"question\":\"an unrelated question " + UUID.randomUUID() + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answered").value(false))
				.andExpect(jsonPath("$.answer").value(RagPromptBuilder.NO_ANSWER_MESSAGE))
				.andExpect(jsonPath("$.citations").isEmpty())
				.andExpect(jsonPath("$.usage").isEmpty())
				.andExpect(jsonPath("$.model").isEmpty())
				.andExpect(jsonPath("$.retrieval.resultCount").value(0))
				.andExpect(jsonPath("$.retrieval.includedChunkCount").value(0));

		then(chatModel).shouldHaveNoInteractions();
	}

	@Test
	void appendsToTheSameThreadAndRejectsAnotherDocument() throws Exception {
		long first = upload(SamplePdfFactory.createPdf("First contract " + UUID.randomUUID()), "first.pdf");
		long second = upload(SamplePdfFactory.createPdf("Second contract " + UUID.randomUUID()), "second.pdf");
		var initial = mockMvc.perform(post("/api/v1/documents/{id}/ask", first)
						.contentType("application/json").content("{\"question\":\"unrelated subject\"}"))
				.andExpect(status().isOk()).andReturn();
		Number id = JsonPath.read(initial.getResponse().getContentAsString(), "$.conversationId");
		String request = "{\"question\":\"another topic\",\"conversationId\":" + id + "}";
		mockMvc.perform(post("/api/v1/documents/{id}/ask", first)
						.contentType("application/json").content(request))
				.andExpect(status().isOk()).andExpect(jsonPath("$.conversationId").value(id));
		mockMvc.perform(post("/api/v1/documents/{id}/ask", second)
						.contentType("application/json").content(request))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_CONVERSATION"));
		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
						"/api/v1/conversations/{id}/messages", id))
				.andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4));
		then(chatModel).shouldHaveNoInteractions();
	}

	private long upload(byte[] pdf, String filename) throws Exception {
		MvcResult result = mockMvc.perform(multipart("/api/v1/documents")
						.file(new org.springframework.mock.web.MockMultipartFile(
								"file", filename, "application/pdf", pdf)))
				.andExpect(status().isCreated())
				.andReturn();
		Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
		return id.longValue();
	}

	private ChatResponse response(String text) {
		return ChatResponse.builder()
				.generations(List.of(new Generation(new AssistantMessage(text))))
				.metadata(ChatResponseMetadata.builder()
						.model("mock-model")
						.usage(new DefaultUsage(100, 20, 120))
						.build())
				.build();
	}

	private static Path createStorageRoot() {
		try {
			return Files.createTempDirectory("documind-chat-test-storage-");
		}
		catch (IOException exception) {
			throw new ExceptionInInitializerError(exception);
		}
	}
}
