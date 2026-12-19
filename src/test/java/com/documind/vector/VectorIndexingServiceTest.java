package com.documind.vector;

import com.documind.config.EmbeddingProperties;
import com.documind.config.QdrantProperties;
import com.documind.entity.Document;
import com.documind.entity.DocumentChunk;
import com.documind.entity.DocumentChunkEmbedding;
import com.documind.entity.DocumentStatus;
import com.documind.entity.User;
import com.documind.exception.DocumentNotIndexableException;
import com.documind.exception.EmbeddingSpaceMismatchException;
import com.documind.exception.VectorIndexingException;
import com.documind.exception.VectorStoreUnavailableException;
import com.documind.repository.DocumentRepository;
import com.documind.util.Hashing;
import com.documind.util.VectorCodec;
import com.google.common.util.concurrent.Futures;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Common.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.ai.vectorstore.EmbeddedDocument;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter.Expression;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VectorIndexingServiceTest {

	private static final Long USER_ID = 7L;
	private static final Long DOCUMENT_ID = 42L;
	private static final int DIMENSIONS = 4;

	@Mock
	private VectorStore vectorStore;

	@Mock
	private QdrantClient qdrantClient;

	@Mock
	private DocumentRepository documentRepository;

	@Mock
	private DocumentIndexingSourceLoader sourceLoader;

	@Mock
	private QdrantCollectionManager collectionManager;

	private VectorIndexingService service;
	private EmbeddingProperties embeddingProperties;
	private User owner;
	private Document document;

	@BeforeEach
	void setUp() {
		embeddingProperties = new EmbeddingProperties(
				"local", "documind-local-hash-v1", DIMENSIONS, 4,
				"test_collection_v1", "COSINE");
		QdrantProperties qdrantProperties = new QdrantProperties(
				"localhost", 6334, false, null, 5, 2, true, true);
		service = new VectorIndexingService(vectorStore, qdrantClient, documentRepository,
				sourceLoader, embeddingProperties, qdrantProperties, collectionManager);
		given(collectionManager.collectionName()).willReturn("test_collection_v1");

		owner = new User("demo@documind.local", "hash", "Demo");
		ReflectionTestUtils.setField(owner, "id", USER_ID);
		document = documentWithChunks(5, "local", "documind-local-hash-v1", DIMENSIONS);
		document.markEmbedded(5);
	}

	@Test
	void buildsPayloadAndPrecomputedVectorsWithoutCallingAnEmbeddingModel() {
		VectorIndexingService.IndexingPlan plan = service.planFrom(document);

		assertThat(plan.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(plan.userId()).isEqualTo(USER_ID);
		assertThat(plan.filename()).isEqualTo("test.pdf");
		assertThat(plan.entries()).hasSize(5);

		EmbeddedDocument entry = plan.entries().get(0);
		assertThat(entry.embedding()).containsExactly(1.0f, 0.0f, 0.0f, 0.0f);
		assertThat(entry.document().getId())
				.isEqualTo(document.getChunks().get(0).getQdrantPointId());
		assertThat(entry.document().getText()).isEqualTo(document.getChunks().get(0).getContent());
		assertThat(entry.document().getMetadata())
				.containsEntry("userId", String.valueOf(USER_ID))
				.containsEntry("documentId", String.valueOf(DOCUMENT_ID))
				.containsEntry("chunkId", "100")
				.containsEntry("chunkIndex", 0)
				.containsEntry("pageNumber", 1)
				.containsEntry("filename", "test.pdf")
				.containsEntry("tokenCount", 3)
				.containsEntry("embeddingProvider", "local")
				.containsEntry("embeddingModel", "documind-local-hash-v1")
				.containsEntry("embeddingDimensions", DIMENSIONS)
				.containsEntry("embeddingSpace", "local:documind-local-hash-v1:4");
	}

	@Test
	void deletesOldPointsBeforeUpsertingStableIdsInBatches() {
		VectorIndexingService.IndexingPlan plan = service.planFrom(document);

		service.index(plan);

		InOrder order = inOrder(vectorStore);
		order.verify(vectorStore).delete(any(Expression.class));
		order.verify(vectorStore, times(3)).upsert(anyList());

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<EmbeddedDocument>> batchCaptor = ArgumentCaptor.forClass(List.class);
		verify(vectorStore, times(3)).upsert(batchCaptor.capture());
		assertThat(batchCaptor.getAllValues()).extracting(List::size).containsExactly(2, 2, 1);

		List<String> expectedPointIds = plan.entries().stream()
				.map(entry -> entry.document().getId())
				.toList();
		List<String> writtenPointIds = batchCaptor.getAllValues().stream()
				.flatMap(List::stream)
				.map(entry -> entry.document().getId())
				.toList();
		assertThat(writtenPointIds).containsExactlyElementsOf(expectedPointIds);
	}

	@Test
	void reindexingTheSameDocumentReplacesPointsInsteadOfDuplicatingThem() {
		VectorIndexingService.IndexingPlan plan = service.planFrom(document);

		service.index(plan);
		service.index(plan);

		verify(vectorStore, times(2)).delete(any(Expression.class));
		verify(vectorStore, times(6)).upsert(anyList());
	}

	@Test
	void marksTheDocumentIndexedAfterAllBatchesSucceed() {
		given(documentRepository.findById(DOCUMENT_ID)).willReturn(Optional.of(document));

		service.indexDocument(document);

		assertThat(document.getStatus()).isEqualTo(DocumentStatus.INDEXED);
		assertThat(document.getIndexedAt()).isNotNull();
		assertThat(document.getErrorMessage()).isNull();
		then(documentRepository).should().saveAndFlush(document);
	}

	@Test
	void marksTheDocumentFailedAndDeletesPartialPointsWhenAnUpsertFails() {
		given(documentRepository.findById(DOCUMENT_ID)).willReturn(Optional.of(document));
		doThrow(new IllegalStateException("qdrant rejected the batch"))
				.when(vectorStore).upsert(anyList());

		assertThatThrownBy(() -> service.indexDocument(document))
				.isInstanceOf(VectorIndexingException.class)
				.hasMessageContaining(String.valueOf(DOCUMENT_ID));

		assertThat(document.getStatus()).isEqualTo(DocumentStatus.FAILED);
		assertThat(document.getErrorMessage()).contains("Vector indexing failed");
		verify(vectorStore, times(2)).delete(any(Expression.class));
	}

	@Test
	void mapsAnUnavailableQdrantToServiceUnavailable() {
		given(documentRepository.findById(DOCUMENT_ID)).willReturn(Optional.of(document));
		doThrow(new StatusRuntimeException(Status.UNAVAILABLE))
				.when(vectorStore).delete(any(Expression.class));

		assertThatThrownBy(() -> service.indexDocument(document))
				.isInstanceOf(VectorStoreUnavailableException.class);

		assertThat(document.getStatus()).isEqualTo(DocumentStatus.FAILED);
		verify(vectorStore, times(2)).delete(any(Expression.class));
	}

	@Test
	void rejectsADocumentWithoutChunks() {
		Document empty = new Document(owner, "empty.pdf", "key", "application/pdf",
				100, "sha", 1);
		ReflectionTestUtils.setField(empty, "id", 99L);

		assertThatThrownBy(() -> service.planFrom(empty))
				.isInstanceOf(DocumentNotIndexableException.class)
				.hasMessageContaining("99");
	}

	@Test
	void rejectsVectorsFromAnotherEmbeddingSpace() {
		Document other = documentWithChunks(1, "openai", "text-embedding-3-small", DIMENSIONS);
		other.markEmbedded(1);

		assertThatThrownBy(() -> service.planFrom(other))
				.isInstanceOf(EmbeddingSpaceMismatchException.class)
				.hasMessageContaining("openai:text-embedding-3-small:4");
	}

	@Test
	void countsPointsWithBothTenantAndDocumentFilters() {
		given(qdrantClient.countAsync(eq("test_collection_v1"), any(Filter.class), eq(true),
				any(Duration.class))).willReturn(Futures.immediateFuture(5L));

		assertThat(service.countPoints(DOCUMENT_ID, USER_ID)).isEqualTo(5L);

		ArgumentCaptor<Filter> filterCaptor = ArgumentCaptor.forClass(Filter.class);
		verify(qdrantClient).countAsync(eq("test_collection_v1"), filterCaptor.capture(),
				eq(true), any(Duration.class));
		assertThat(filterCaptor.getValue().toString())
				.contains("userId", String.valueOf(USER_ID), "documentId",
						String.valueOf(DOCUMENT_ID));
	}

	private Document documentWithChunks(int count, String provider, String model, int dimensions) {
		Document result = new Document(owner, "test.pdf", "key", "application/pdf",
				1_000, "sha", 1);
		ReflectionTestUtils.setField(result, "id", DOCUMENT_ID);

		List<DocumentChunk> chunks = new ArrayList<>(count);
		for (int index = 0; index < count; index++) {
			String content = "chunk " + index + " " + UUID.randomUUID();
			DocumentChunk chunk = new DocumentChunk(result, index, 1, content, 3,
					content.length(),
					Hashing.sha256Hex(content.getBytes(StandardCharsets.UTF_8)),
					UUID.randomUUID().toString());
			chunk.attachEmbedding(new DocumentChunkEmbedding(provider, model, dimensions,
					VectorCodec.toBytes(new float[] { 1.0f, 0.0f, 0.0f, 0.0f }),
					Hashing.sha256Hex(VectorCodec.toBytes(new float[] { 1.0f, 0.0f, 0.0f, 0.0f }))));
			ReflectionTestUtils.setField(chunk, "id", 100L + index);
			result.addChunk(chunk);
			chunks.add(chunk);
		}
		return result;
	}
}
