package com.documind.retrieval;

import com.documind.config.RetrievalProperties;
import com.documind.dto.RetrievalResponse;
import com.documind.dto.RetrievedChunkResponse;
import com.documind.embedding.EmbeddingService;
import com.documind.entity.Document;
import com.documind.entity.DocumentStatus;
import com.documind.entity.User;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.DocumentNotFoundException;
import com.documind.exception.DocumentNotIndexedException;
import com.documind.exception.InvalidRequestException;
import com.documind.exception.VectorSearchException;
import com.documind.exception.VectorStoreUnavailableException;
import com.documind.repository.DocumentRepository;
import com.documind.security.CurrentUserProvider;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class RetrievalServiceTest {

	private static final Long USER_ID = 7L;
	private static final Long DOCUMENT_ID = 42L;

	@Mock
	private VectorStore vectorStore;

	@Mock
	private EmbeddingService embeddingService;

	@Mock
	private CurrentUserProvider currentUserProvider;

	@Mock
	private DocumentRepository documentRepository;

	private RetrievalService service;
	private User owner;

	@BeforeEach
	void setUp() {
		RetrievalProperties properties = new RetrievalProperties(6, 20, 0.30, 2_000);
		service = new RetrievalService(vectorStore, embeddingService, properties,
				currentUserProvider, documentRepository);

		owner = new User("demo@documind.local", "hash", "Demo");
		ReflectionTestUtils.setField(owner, "id", USER_ID);
		// Validation tests reject the request before the current user is read.
		lenient().when(currentUserProvider.currentUser()).thenReturn(owner);
	}

	@Test
	void searchesWithUserAndDocumentFiltersAndMapsCitationMetadata() {
		Document indexed = indexedDocument();
		given(documentRepository.findByIdAndOwnerId(DOCUMENT_ID, USER_ID))
				.willReturn(Optional.of(indexed));

		float[] queryVector = new float[] { 1, 0, 0, 0 };
		given(embeddingService.embedQuery("what is the notice period?"))
				.willReturn(queryVector);
		given(vectorStore.similaritySearch(any(float[].class), any(SearchRequest.class)))
				.willReturn(List.of(hit()));

		RetrievalResponse response = service.search("  what is the notice period?  ", DOCUMENT_ID, 3);

		assertThat(response.query()).isEqualTo("what is the notice period?");
		assertThat(response.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(response.topK()).isEqualTo(3);
		assertThat(response.similarityThreshold()).isEqualTo(0.30);
		assertThat(response.resultCount()).isEqualTo(1);

		RetrievedChunkResponse result = response.results().get(0);
		assertThat(result.rank()).isEqualTo(1);
		assertThat(result.pointId()).isEqualTo("4f1c9f5a-1c0e-4a8f-9f6d-31a3f6e2a001");
		assertThat(result.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(result.chunkId()).isEqualTo(100L);
		assertThat(result.chunkIndex()).isZero();
		assertThat(result.pageNumber()).isEqualTo(2);
		assertThat(result.filename()).isEqualTo("contract.pdf");
		assertThat(result.content()).isEqualTo("Either party may terminate with 30 days notice.");
		assertThat(result.score()).isEqualTo(0.87);
		assertThat(result.distance()).isEqualTo(0.13);
		assertThat(result.tokenCount()).isEqualTo(9);
		assertThat(result.contentHash()).isEqualTo("a".repeat(64));
		assertThat(result.embeddingSpace()).isEqualTo("local:documind-local-hash-v1:1536");

		ArgumentCaptor<SearchRequest> requestCaptor = ArgumentCaptor.forClass(SearchRequest.class);
		then(vectorStore).should().similaritySearch(eq(queryVector), requestCaptor.capture());
		SearchRequest request = requestCaptor.getValue();
		assertThat(request.getTopK()).isEqualTo(3);
		assertThat(request.getSimilarityThreshold()).isEqualTo(0.30);
		assertThat(request.getFilterExpression().toString())
				.contains("userId", String.valueOf(USER_ID), "documentId",
						String.valueOf(DOCUMENT_ID));
	}

	@Test
	void alwaysFiltersByTheCurrentUserWhenNoDocumentIsSelected() {
		float[] queryVector = new float[] { 0, 1, 0, 0 };
		given(embeddingService.embedQuery("question")).willReturn(queryVector);
		given(vectorStore.similaritySearch(any(float[].class), any(SearchRequest.class)))
				.willReturn(List.of());

		service.search("question", null, null);

		ArgumentCaptor<SearchRequest> requestCaptor = ArgumentCaptor.forClass(SearchRequest.class);
		then(vectorStore).should().similaritySearch(eq(queryVector), requestCaptor.capture());
		SearchRequest request = requestCaptor.getValue();
		assertThat(request.getTopK()).isEqualTo(6);
		assertThat(request.getFilterExpression().toString())
				.contains("userId", String.valueOf(USER_ID))
				.doesNotContain("documentId");
		then(documentRepository).should(never()).findByIdAndOwnerId(any(), any());
	}

	@Test
	void rejectsBlankQueriesAndInvalidTopK() {
		assertThatThrownBy(() -> service.search("   ", null, 3))
				.isInstanceOf(InvalidRequestException.class)
				.satisfies(exception -> assertThat(((InvalidRequestException) exception).getCode())
						.isEqualTo(ApiErrorCode.INVALID_SEARCH_QUERY));

		assertThatThrownBy(() -> service.search("question", null, 0))
				.isInstanceOf(InvalidRequestException.class)
				.satisfies(exception -> assertThat(((InvalidRequestException) exception).getCode())
						.isEqualTo(ApiErrorCode.INVALID_TOP_K));

		assertThatThrownBy(() -> service.search("question", null, 21))
				.isInstanceOf(InvalidRequestException.class)
				.satisfies(exception -> assertThat(((InvalidRequestException) exception).getCode())
						.isEqualTo(ApiErrorCode.INVALID_TOP_K));
	}

	@Test
	void rejectsQueriesAboveTheConfiguredLength() {
		assertThatThrownBy(() -> service.search("x".repeat(2_001), null, 3))
				.isInstanceOf(InvalidRequestException.class)
				.satisfies(exception -> assertThat(((InvalidRequestException) exception).getCode())
						.isEqualTo(ApiErrorCode.INVALID_SEARCH_QUERY));
	}

	@Test
	void requiresTheDocumentToBelongToTheCurrentUser() {
		given(documentRepository.findByIdAndOwnerId(DOCUMENT_ID, USER_ID))
				.willReturn(Optional.empty());

		assertThatThrownBy(() -> service.search("question", DOCUMENT_ID, 3))
				.isInstanceOf(DocumentNotFoundException.class)
				.satisfies(exception -> assertThat(((DocumentNotFoundException) exception).getCode())
						.isEqualTo(ApiErrorCode.DOCUMENT_NOT_FOUND));

		then(embeddingService).should(never()).embedQuery(any());
	}

	@Test
	void refusesToSearchADocumentThatIsNotIndexed() {
		Document document = indexedDocument();
		document.markEmbedded(1);
		given(documentRepository.findByIdAndOwnerId(DOCUMENT_ID, USER_ID))
				.willReturn(Optional.of(document));

		assertThatThrownBy(() -> service.search("question", DOCUMENT_ID, 3))
				.isInstanceOf(DocumentNotIndexedException.class)
				.satisfies(exception -> assertThat(((DocumentNotIndexedException) exception).getCode())
						.isEqualTo(ApiErrorCode.DOCUMENT_NOT_INDEXED));

		then(vectorStore).should(never()).similaritySearch(any(float[].class), any(SearchRequest.class));
	}

	@Test
	void mapsTransportFailuresToServiceUnavailable() {
		given(embeddingService.embedQuery("question")).willReturn(new float[] { 1, 0, 0, 0 });
		given(vectorStore.similaritySearch(any(float[].class), any(SearchRequest.class)))
				.willThrow(new StatusRuntimeException(Status.UNAVAILABLE));

		assertThatThrownBy(() -> service.search("question", null, 3))
				.isInstanceOf(VectorStoreUnavailableException.class)
				.satisfies(exception -> assertThat(((VectorStoreUnavailableException) exception).getCode())
						.isEqualTo(ApiErrorCode.VECTOR_STORE_UNAVAILABLE));
	}

	@Test
	void mapsNonTransportFailuresToVectorSearchFailed() {
		given(embeddingService.embedQuery("question")).willReturn(new float[] { 1, 0, 0, 0 });
		given(vectorStore.similaritySearch(any(float[].class), any(SearchRequest.class)))
				.willThrow(new IllegalStateException("bad filter"));

		assertThatThrownBy(() -> service.search("question", null, 3))
				.isInstanceOf(VectorSearchException.class)
				.satisfies(exception -> assertThat(((VectorSearchException) exception).getCode())
						.isEqualTo(ApiErrorCode.VECTOR_SEARCH_FAILED));
	}

	private Document indexedDocument() {
		Document document = new Document(owner, "contract.pdf", "key", "application/pdf",
				1_000, "sha", 3);
		ReflectionTestUtils.setField(document, "id", DOCUMENT_ID);
		document.markEmbedded(1);
		document.markIndexed();
		return document;
	}

	private org.springframework.ai.document.Document hit() {
		return org.springframework.ai.document.Document.builder()
				.id("4f1c9f5a-1c0e-4a8f-9f6d-31a3f6e2a001")
				.text("Either party may terminate with 30 days notice.")
				.metadata(Map.of(
						"documentId", DOCUMENT_ID,
						"chunkId", 100L,
						"chunkIndex", 0,
						"pageNumber", 2,
						"filename", "contract.pdf",
						"tokenCount", 9,
						"contentHash", "a".repeat(64),
						"embeddingSpace", "local:documind-local-hash-v1:1536"))
				.score(0.87)
				.build();
	}
}
