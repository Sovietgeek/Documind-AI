package com.documind;

import com.documind.config.EmbeddingProperties;
import com.documind.entity.Document;
import com.documind.entity.DocumentChunk;
import com.documind.entity.DocumentChunkEmbedding;
import com.documind.entity.DocumentPage;
import com.documind.entity.DocumentStatus;
import com.documind.embedding.EmbeddingService;
import com.documind.repository.DocumentChunkEmbeddingRepository;
import com.documind.repository.DocumentChunkRepository;
import com.documind.repository.DocumentPageRepository;
import com.documind.repository.DocumentRepository;
import com.documind.security.CurrentUserProvider;
import com.documind.storage.FileStorage;
import com.documind.support.SamplePdfFactory;
import com.documind.util.Hashing;
import com.documind.util.VectorCodec;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.EmbeddedDocument;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end upload test through MVC, validation, PDFBox, MySQL, and local storage.
 * The test transaction rolls metadata back; temporary files are removed after the class.
 */
@org.springframework.test.context.ActiveProfiles("demo")
@SpringBootTest(properties = {
		"documind.documents.max-file-size=100KB",
		"documind.chunking.chunk-size-tokens=50",
		"documind.chunking.overlap-tokens=10",
		"documind.chunking.min-chunk-size-chars=0",
		"documind.chunking.min-chunk-length-to-embed=1",
		// Keep test vectors out of the development collection. Qdrant writes are not
		// transactional, so they are removed explicitly after each test.
		"documind.embedding.collection-name=documind_chunks_test_v1"
})
@AutoConfigureMockMvc
@Transactional
class DocumentUploadIntegrationTest {

	private static final Path STORAGE_ROOT = createStorageRoot();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private DocumentRepository documentRepository;

	@Autowired
	private DocumentPageRepository pageRepository;

	@Autowired
	private DocumentChunkRepository chunkRepository;

	@Autowired
	private DocumentChunkEmbeddingRepository embeddingRepository;

	@Autowired
	private EmbeddingProperties embeddingProperties;

	@Autowired
	private FileStorage fileStorage;

	@Autowired
	private VectorStore vectorStore;

	@Autowired
	private CurrentUserProvider currentUserProvider;

	@Autowired
	private EmbeddingService embeddingService;

	@DynamicPropertySource
	static void storageProperties(DynamicPropertyRegistry registry) {
		registry.add("documind.storage.root", () -> STORAGE_ROOT.toString());
	}

	/**
	 * MySQL rows are rolled back by the test transaction, but Qdrant is an external
	 * service. Remove this user's points from the dedicated test collection so tests
	 * cannot influence each other or a later run.
	 */
	@AfterEach
	void removeTestVectors() {
		try {
			Long userId = currentUserProvider.currentUser().getId();
			vectorStore.delete(new FilterExpressionBuilder()
					.eq("userId", userId.toString()).build());
		}
		catch (RuntimeException exception) {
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
	void uploadsPdfExtractsPagesChunksAndEmbeddings() throws Exception {
		String pageOne = "Phase three page one " + UUID.randomUUID();
		String pageTwo = "Phase three page two " + UUID.randomUUID();
		String pageThree = "Phase three page three " + UUID.randomUUID();
		byte[] pdf = SamplePdfFactory.createPdf(pageOne, pageTwo, pageThree);

		MvcResult upload = upload(pdf, "sample.pdf", "application/pdf")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.originalFilename").value("sample.pdf"))
				.andExpect(jsonPath("$.mimeType").value("application/pdf"))
				.andExpect(jsonPath("$.status").value("INDEXED"))
				.andExpect(jsonPath("$.indexedAt").isNotEmpty())
				.andExpect(jsonPath("$.pageCount").value(3))
				.andExpect(jsonPath("$.chunkCount").value(3))
				.andReturn();

		long id = documentId(upload);

		mockMvc.perform(get("/api/v1/documents/{id}", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.pageCount").value(3))
				.andExpect(jsonPath("$.chunkCount").value(3))
				.andExpect(jsonPath("$.status").value("INDEXED"))
				.andExpect(jsonPath("$.indexedAt").isNotEmpty());

		mockMvc.perform(get("/api/v1/documents/{id}/pages", id).param("size", "10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.content[0].pageNumber").value(1))
				.andExpect(jsonPath("$.content[0].content", containsString(pageOne)))
				.andExpect(jsonPath("$.content[1].pageNumber").value(2))
				.andExpect(jsonPath("$.content[1].content", containsString(pageTwo)))
				.andExpect(jsonPath("$.content[2].pageNumber").value(3))
				.andExpect(jsonPath("$.content[2].content", containsString(pageThree)));

		mockMvc.perform(get("/api/v1/documents/{id}/chunks", id).param("size", "10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.content[0].chunkIndex").value(0))
				.andExpect(jsonPath("$.content[0].pageNumber").value(1))
				.andExpect(jsonPath("$.content[0].content", containsString(pageOne)))
				.andExpect(jsonPath("$.content[0].tokenCount").isNumber())
				.andExpect(jsonPath("$.content[1].chunkIndex").value(1))
				.andExpect(jsonPath("$.content[1].pageNumber").value(2))
				.andExpect(jsonPath("$.content[1].content", containsString(pageTwo)))
				.andExpect(jsonPath("$.content[2].chunkIndex").value(2))
				.andExpect(jsonPath("$.content[2].pageNumber").value(3))
				.andExpect(jsonPath("$.content[2].content", containsString(pageThree)))
				.andExpect(jsonPath("$.content[0].vector").doesNotExist())
				.andExpect(jsonPath("$.content[0].embedding").doesNotExist());

		Document document = documentRepository.findById(id).orElseThrow();
		assertThat(document.getStatus()).isEqualTo(DocumentStatus.INDEXED);
		assertThat(document.getPageCount()).isEqualTo(3);
		assertThat(document.getChunkCount()).isEqualTo(3);
		assertThat(document.getIndexedAt()).isNotNull();
		assertThat(document.getStorageKey()).doesNotContain("..");
		assertThat(Files.exists(STORAGE_ROOT.resolve(document.getStorageKey()))).isTrue();
		assertThat(new String(fileStorage.read(document.getStorageKey()), StandardCharsets.US_ASCII))
				.startsWith("%PDF-");

		Page<DocumentPage> pages = pageRepository.findAllByDocumentId(id,
				PageRequest.of(0, 10, Sort.by("pageNumber")));
		assertThat(pages.getTotalElements()).isEqualTo(3);
		assertThat(pages.getContent()).extracting(DocumentPage::getPageNumber)
				.containsExactly(1, 2, 3);

		Page<DocumentChunk> chunks = chunkRepository.findAllByDocumentId(id,
				PageRequest.of(0, 10, Sort.by("chunkIndex")));
		assertThat(chunks.getTotalElements()).isEqualTo(3);
		assertThat(chunks.getContent()).extracting(DocumentChunk::getChunkIndex)
				.containsExactly(0, 1, 2);
		assertThat(chunks.getContent()).extracting(DocumentChunk::getPageNumber)
				.containsExactly(1, 2, 3);
		assertThat(chunks.getContent()).extracting(DocumentChunk::getQdrantPointId)
				.doesNotHaveDuplicates();
		assertThat(chunks.getContent()).allSatisfy(chunk -> {
			assertThat(chunk.getTokenCount()).isPositive();
			assertThat(chunk.getCharacterCount()).isEqualTo(chunk.getContent().length());
			assertThat(chunk.getContentHash()).isEqualTo(Hashing.sha256Hex(
					chunk.getContent().getBytes(StandardCharsets.UTF_8)));
			assertThat(UUID.fromString(chunk.getQdrantPointId())).isNotNull();

			DocumentChunkEmbedding embedding = embeddingRepository.findByChunkId(chunk.getId())
					.orElseThrow();
			assertThat(embedding.getProvider()).isEqualTo(embeddingProperties.provider());
			assertThat(embedding.getModel()).isEqualTo(embeddingProperties.model());
			assertThat(embedding.getDimensions()).isEqualTo(embeddingProperties.dimensions());
			assertThat(embedding.getVector()).hasSize(embeddingProperties.dimensions() * Float.BYTES);
			assertThat(VectorCodec.fromBytes(embedding.getVector()))
					.hasSize(embeddingProperties.dimensions());
			assertThat(embedding.getVectorHash()).isEqualTo(Hashing.sha256Hex(embedding.getVector()));
		});
	}

	@Test
	void createsMultipleOverlappingChunksOnOnePage() throws Exception {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < 300; i++) {
			text.append("token").append(i).append(' ');
		}
		byte[] pdf = SamplePdfFactory.createPdf(text.toString());

		MvcResult upload = upload(pdf, "long.pdf", "application/pdf")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("INDEXED"))
				.andExpect(jsonPath("$.indexedAt").isNotEmpty())
				.andExpect(jsonPath("$.pageCount").value(1))
				.andReturn();

		long id = documentId(upload);
		Page<DocumentChunk> chunks = chunkRepository.findAllByDocumentId(id,
				PageRequest.of(0, 100, Sort.by("chunkIndex")));

		assertThat(chunks.getTotalElements()).isGreaterThan(1);
		assertThat(chunks.getContent()).allSatisfy(chunk -> {
			assertThat(chunk.getPageNumber()).isEqualTo(1);
			assertThat(chunk.getTokenCount()).isBetween(1, 50);
			assertThat(embeddingRepository.findByChunkId(chunk.getId())).isPresent();
		});

		String first = chunks.getContent().get(0).getContent();
		String second = chunks.getContent().get(1).getContent();
		String lastWord = first.substring(first.lastIndexOf(' ') + 1);
		assertThat(second).contains(lastWord);
	}

	@Test
	void sanitizesUnsafeFilenameAndKeepsGeneratedStorageKey() throws Exception {
		byte[] pdf = SamplePdfFactory.createPdf("path safety " + UUID.randomUUID());

		MvcResult upload = upload(pdf, "..\\..\\outside.pdf", "application/pdf")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.originalFilename").value("outside.pdf"))
				.andReturn();

		Document document = documentRepository.findById(documentId(upload)).orElseThrow();
		assertThat(document.getStorageKey()).doesNotContain("..").doesNotContain("outside");
		assertThat(Files.exists(STORAGE_ROOT.resolve(document.getStorageKey()))).isTrue();
	}

	@Test
	void indexStatusMatchesStoredChunksAndReindexIsIdempotent() throws Exception {
		byte[] pdf = SamplePdfFactory.createPdf("reindex " + UUID.randomUUID());
		long id = documentId(upload(pdf, "reindex.pdf", "application/pdf")
				.andExpect(status().isCreated())
				.andReturn());

		mockMvc.perform(get("/api/v1/documents/{id}/index-status", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.documentId").value(id))
				.andExpect(jsonPath("$.status").value("INDEXED"))
				.andExpect(jsonPath("$.expectedChunkCount").value(1))
				.andExpect(jsonPath("$.pointCount").value(1))
				.andExpect(jsonPath("$.collection").value("documind_chunks_test_v1"))
				.andExpect(jsonPath("$.consistent").value(true));

		mockMvc.perform(post("/api/v1/documents/{id}/reindex", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INDEXED"))
				.andExpect(jsonPath("$.indexedAt").isNotEmpty());

		mockMvc.perform(post("/api/v1/documents/{id}/reindex", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INDEXED"));

		mockMvc.perform(get("/api/v1/documents/{id}/index-status", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.pointCount").value(1))
				.andExpect(jsonPath("$.consistent").value(true));
	}

	@Test
	void searchReturnsRankedChunkWithCitationMetadata() throws Exception {
		String text = "retrieval phrase " + UUID.randomUUID();
		byte[] pdf = SamplePdfFactory.createPdf(text);
		long id = documentId(upload(pdf, "retrieval.pdf", "application/pdf")
				.andExpect(status().isCreated())
				.andReturn());

		mockMvc.perform(get("/api/v1/documents/{id}/search", id)
						.param("query", text)
						.param("topK", "3"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.query").value(text))
				.andExpect(jsonPath("$.documentId").value(id))
				.andExpect(jsonPath("$.topK").value(3))
				.andExpect(jsonPath("$.resultCount").value(1))
				.andExpect(jsonPath("$.results[0].rank").value(1))
				.andExpect(jsonPath("$.results[0].documentId").value(id))
				.andExpect(jsonPath("$.results[0].pageNumber").value(1))
				.andExpect(jsonPath("$.results[0].filename").value("retrieval.pdf"))
				.andExpect(jsonPath("$.results[0].content", containsString(text)))
				.andExpect(jsonPath("$.results[0].score").value(greaterThanOrEqualTo(0.3)))
				.andExpect(jsonPath("$.results[0].distance").value(lessThanOrEqualTo(0.7)));
	}

	@Test
	void searchCanBeRestrictedToOneOwnedDocument() throws Exception {
		String textA = "alpha document " + UUID.randomUUID();
		String textB = "beta document " + UUID.randomUUID();
		long idA = documentId(upload(SamplePdfFactory.createPdf(textA),
				"alpha.pdf", "application/pdf").andExpect(status().isCreated()).andReturn());
		long idB = documentId(upload(SamplePdfFactory.createPdf(textB),
				"beta.pdf", "application/pdf").andExpect(status().isCreated()).andReturn());

		mockMvc.perform(get("/api/v1/search")
						.param("query", textB)
						.param("documentId", String.valueOf(idB)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.documentId").value(idB))
				.andExpect(jsonPath("$.resultCount").value(1))
				.andExpect(jsonPath("$.results[*].documentId").value(everyItem(is((int) idB))));

		mockMvc.perform(get("/api/v1/search")
						.param("query", textA)
						.param("documentId", String.valueOf(idB)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.results[*].documentId").value(everyItem(is((int) idB))));

		mockMvc.perform(get("/api/v1/search")
						.param("query", textB)
						.param("topK", "6"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.results[0].documentId").value(idB));
	}

	@Test
	void searchNeverReturnsAnotherUsersPointsEvenForIdenticalText() throws Exception {
		String text = "tenant isolation " + UUID.randomUUID();
		long ownDocumentId = documentId(upload(SamplePdfFactory.createPdf(text),
				"own.pdf", "application/pdf").andExpect(status().isCreated()).andReturn());

		long otherUserId = 987_654_321L;
		long otherDocumentId = 987_654_322L;
		float[] vector = embeddingService.embedQuery(text);
		org.springframework.ai.document.Document otherPoint =
				org.springframework.ai.document.Document.builder()
						.id(UUID.randomUUID().toString())
						.text(text)
						.metadata(Map.of(
								"userId", String.valueOf(otherUserId),
								"documentId", String.valueOf(otherDocumentId),
								"chunkId", "1",
								"chunkIndex", 0,
								"pageNumber", 1,
								"filename", "other.pdf",
								"tokenCount", 3,
								"contentHash", "b".repeat(64),
								"embeddingSpace", embeddingProperties.embeddingSpace()))
						.build();
		vectorStore.upsert(List.of(new EmbeddedDocument(otherPoint, vector)));

		try {
			mockMvc.perform(get("/api/v1/search")
							.param("query", text)
							.param("topK", "10"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.resultCount").value(1))
					.andExpect(jsonPath("$.results[*].documentId")
							.value(everyItem(is((int) ownDocumentId))))
					.andExpect(jsonPath("$.results[*].documentId")
							.value(not(hasItem((int) otherDocumentId))));
		}
		finally {
			vectorStore.delete(new FilterExpressionBuilder()
					.eq("userId", String.valueOf(otherUserId)).build());
		}
	}

	@Test
	void searchRefusesADocumentThatIsNotIndexed() throws Exception {
		String text = "not indexed " + UUID.randomUUID();
		long id = documentId(upload(SamplePdfFactory.createPdf(text),
				"failed.pdf", "application/pdf").andExpect(status().isCreated()).andReturn());

		Document document = documentRepository.findById(id).orElseThrow();
		document.markFailed("simulated indexing failure");
		documentRepository.saveAndFlush(document);

		mockMvc.perform(get("/api/v1/documents/{id}/search", id).param("query", text))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DOCUMENT_NOT_INDEXED"))
				.andExpect(jsonPath("$.documentId").value(id))
				.andExpect(jsonPath("$.documentStatus").value("FAILED"));
	}

	@Test
	void searchRejectsInvalidQueriesAndDocumentFilters() throws Exception {
		mockMvc.perform(get("/api/v1/search").param("query", "   "))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_SEARCH_QUERY"));

		mockMvc.perform(get("/api/v1/search")
						.param("query", "hello")
						.param("topK", "21"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_TOP_K"));

		mockMvc.perform(get("/api/v1/search"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

		mockMvc.perform(get("/api/v1/search")
						.param("query", "hello")
						.param("documentId", "999999"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"));
	}

	@Test
	void rejectsDuplicateContentForTheSameUser() throws Exception {
		byte[] pdf = SamplePdfFactory.createPdf("duplicate " + UUID.randomUUID());

		upload(pdf, "first.pdf", "application/pdf").andExpect(status().isCreated());

		upload(pdf, "second.pdf", "application/pdf")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DUPLICATE_DOCUMENT"));
	}

	@Test
	void rejectsPasswordProtectedPdfWithoutSavingMetadata() throws Exception {
		byte[] encrypted = SamplePdfFactory.createEncryptedPdf("protected");
		long before = documentRepository.count();

		upload(encrypted, "protected.pdf", "application/pdf")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PDF_ENCRYPTED"));

		assertThat(documentRepository.count()).isEqualTo(before);
	}

	@Test
	void rejectsMalformedPdfWithoutSavingMetadata() throws Exception {
		byte[] valid = SamplePdfFactory.createPdf("truncated " + UUID.randomUUID());
		byte[] truncated = Arrays.copyOf(valid, valid.length / 2);
		long before = documentRepository.count();

		upload(truncated, "broken.pdf", "application/pdf")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PDF_MALFORMED"));

		assertThat(documentRepository.count()).isEqualTo(before);
	}

	@Test
	void rejectsEmptyAndNonPdfFiles() throws Exception {
		long before = documentRepository.count();

		upload(new byte[0], "empty.pdf", "application/pdf")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("FILE_EMPTY"));

		upload("plain text".getBytes(StandardCharsets.UTF_8), "notes.txt", "text/plain")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_FILE_TYPE"));

		assertThat(documentRepository.count()).isEqualTo(before);
	}

	@Test
	void rejectsFileAboveConfiguredLimit() throws Exception {
		byte[] tooLarge = new byte[101 * 1024];
		Arrays.fill(tooLarge, (byte) 'A');
		System.arraycopy("%PDF-".getBytes(StandardCharsets.US_ASCII), 0, tooLarge, 0, 5);

		upload(tooLarge, "large.pdf", "application/pdf")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
	}

	private ResultActions upload(byte[] content, String filename, String contentType) throws Exception {
		return mockMvc.perform(multipart("/api/v1/documents")
				.file(new org.springframework.mock.web.MockMultipartFile(
						"file", filename, contentType, content)));
	}

	private long documentId(MvcResult result) throws Exception {
		Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
		return id.longValue();
	}

	private static Path createStorageRoot() {
		try {
			return Files.createTempDirectory("documind-test-storage-");
		}
		catch (IOException exception) {
			throw new ExceptionInInitializerError(exception);
		}
	}
}
