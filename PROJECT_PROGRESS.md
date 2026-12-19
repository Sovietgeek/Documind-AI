# Current milestone · 19 December 2026

[M5 operations](docs/blueprint/M5-operations.md) covers the private dashboard, background imports, storage cleanup, quotas and sentence reranking. The local application is separate from the public browser demo. See the [release rehearsal](docs/blueprint/M5-release.md) before moving to hosting.

## Earlier implementation notes

> **17 December 2026** — See the [current interview guide](docs/interview.md). Spring Security accounts and a separate demo profile are implemented. Maven verify passed 144 tests. A separate Ollama smoke test indexed the sample with Nomic, generated a MySQL answer with Llama 3.2 and confirmed the page 2 citation in saved history. Browser edition search passed eight Node tests. Added public guest access, in-browser DistilBERT extraction, automatic evidence rechecks and Supabase bookmark policies. Account email delivery still needs real-user verification. Earlier phase notes below are historical.
# DocuMind AI — Project Progress

**Last updated:** 2026-12-05  
**Current phase:** Phase 5 complete — Grounded RAG Chat  
**Next phase:** Phase 6 — Streaming and Conversation UX

The approved design is in [`docs/phase-0-architecture.md`](docs/phase-0-architecture.md).  
Phase 3 design details are in
[`docs/phase-3-chunking-embeddings.md`](docs/phase-3-chunking-embeddings.md).  
Phase 4 details are in [`docs/phase-4-qdrant-retrieval.md`](docs/phase-4-qdrant-retrieval.md).  
Phase 5 details are in [`docs/phase-5-rag-chat.md`](docs/phase-5-rag-chat.md).

Qdrant indexing, similarity search, and synchronous grounded document Q&A are
implemented. Conversation history, streaming, and message persistence are **not
implemented yet**.

---

## Phase status

| Phase | Scope | Status |
|---|---|---|
| 0 | Architecture and approval | Complete |
| 1 | Backend foundation, configuration, health check | Complete |
| 2 | Document upload, validation, PDF extraction, page persistence | Complete |
| 3 | Token-aware chunking, Spring AI embeddings, chunk persistence | Complete |
| 4 | Qdrant indexing and retrieval | Complete |
| 5 | Synchronous grounded RAG chat | Complete |
| 6 | Streaming and conversation UX | Not started |
| 7 | Authentication and multi-tenancy | Not started |
| 8 | Hardening and evaluation | Not started |
| 9 | Deployment | Not started |
| 10 | Optional enhancements | Not started |

---

## Current stack

| Item | Value |
|---|---|
| Java | Temurin 21.0.11 LTS |
| Spring Boot | 4.2.0 |
| Build | Maven Wrapper 3.10.2 (`mvnw.cmd`) |
| Web | Spring MVC (`spring-boot-starter-webmvc`) |
| Persistence | Spring Data JPA / Hibernate 7.4.15 |
| Database | MySQL 8.4.13 in Docker on host port **3308** |
| PDF library | Apache PDFBox **3.0.8** |
| Migrations | Flyway; V1, V2, and V3 applied |
| File storage | Local `data/uploads` directory |
| AI | Spring AI **2.1.0**, OpenAI starter, jtokkit **1.1.0** |
| Chunking | Token-aware, page-local, 800 tokens with 100 overlap by default |
| Production embedding | OpenAI `text-embedding-3-small`, 1536 dimensions |
| Local embedding | Offline deterministic hash adapter for dev/tests |
| Qdrant | 1.18.3 in Docker, gRPC port `6334`; collection 1536/COSINE |
| Retrieval | Spring AI `VectorStore` similarity search; topK 6, threshold 0.30 |
| Chat | Spring AI `ChatClient` over a provider-neutral `ChatModel`; disabled by default |
| Production chat | OpenAI `gpt-6-luna` (configured, not live-verified) |

### Local MySQL decision

The machine has MySQL 8.0.45 on port 3307 and MySQL 9.1 on port 3306.
The 8.0 instance requires credentials that were not available, so development uses an
isolated **MySQL 8.4 LTS container on port 3308**. This matches the production target
and does not modify either existing installation.

---

## Phase 5 — Grounded RAG Chat

### Why this phase exists

Phases 3 and 4 made document text searchable, but retrieval alone does not answer a
user's question. Phase 5 adds a synchronous, stateless question-answering endpoint that
retrieves relevant chunks, builds a bounded and numbered prompt, calls a Spring AI
`ChatModel`, and returns an answer with citations and token usage.

The endpoint is deliberately scoped to one owned, indexed document. Conversation and
message persistence remain Phase 6 work.

### What was implemented

1. `POST /api/v1/documents/{id}/ask` with a validated question and optional `topK`.
2. Retrieval-first orchestration through the existing `RetrievalService`, preserving
   mandatory user and document filters.
3. A fixed no-answer response when retrieval returns no chunk above the similarity
   threshold; the model is not called in that case.
4. Prompt templates isolated in `src/main/resources/prompts/` instead of Java strings.
5. A token-budgeted prompt builder that numbers sources in rank order and includes
   filename, page, chunk index, similarity, and content.
6. Strict grounding instructions: use only supplied sources, cite with `[n]`, and return
   exactly `INSUFFICIENT_CONTEXT` when the evidence is insufficient.
7. Sentinel handling that maps the control value to a fixed user-facing message and sets
   `answered=false`.
8. Citation parsing that marks which offered sources were referenced by the answer.
   Out-of-range references are ignored.
9. An application-level timeout around the provider call, plus classification of rate
   limits, configuration errors, provider outages, and invalid responses.
10. `LLM_NOT_CONFIGURED` when no `ChatModel` bean exists, so the default offline profile
    never fabricates an answer.
11. 30 new tests, including an end-to-end upload, index, retrieve, prompt, and mocked
    model response.

### API

Base path: `/api/v1`

| Method | Path | Purpose | Success |
|---|---|---|---|
| `POST` | `/documents/{id}/ask` | Grounded answer with citations for one owned document | `200` |

Request:

```json
{
  "question": "What is the notice period?",
  "topK": 3
}
```

`topK` is optional. The response contains `documentId`, `question`, `answered`, `answer`,
`citations`, `usage`, `model`, and `retrieval`. `usage` and `model` are `null` when no
model was called.

### Prompt and grounding contract

- System and user templates live in `prompts/rag-system.st` and `prompts/rag-user.st`.
- Angle-bracket delimiters are used instead of `{}` so JSON-like document text does not
  collide with template placeholders.
- The context budget is measured with the same `cl100k_base` tokenizer used by chunking.
- The highest-ranked chunk is included even if it alone exceeds the budget, so the model
  always receives the best available evidence.
- Source text is labelled untrusted data. This reduces but does not prevent prompt
  injection.

The model must answer in the question's language, cite factual sentences with `[n]`,
and never use outside knowledge. `cited=true` only means the answer contained that
source number; it does not prove the source supports the claim.

### Chat configuration

Chat is disabled by default:

```properties
spring.ai.model.chat=${DOCUMIND_CHAT_PROVIDER:none}
```

Enable OpenAI through the `openai` profile:

```powershell
$env:SPRING_PROFILES_ACTIVE='openai'
$env:OPENAI_API_KEY='sk-...'
.\mvnw.cmd spring-boot:run
```

The `openai` profile also selects OpenAI embeddings. A document indexed with the local
hash adapter should be re-uploaded or reindexed after switching embedding providers.

### Actual Phase 5 verification

Command:

```powershell
$env:JAVA_HOME='C:\Java\jdk-21'
.\mvnw.cmd clean test
```

Actual result:

```text
Tests run: 136, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

| Test class | Tests | Type |
|---|---:|---|
| `ChatPropertiesTest` | 4 | Unit |
| `RagPromptBuilderTest` | 3 | Unit |
| `LlmFailuresTest` | 6 | Unit |
| `DocumentChatServiceTest` | 11 | Unit with mocked `ChatModel` |
| `DocumentChatControllerTest` | 4 | MVC slice |
| `DocumentChatIntegrationTest` | 2 | Full context: MVC + MySQL + Qdrant + mocked model |

Notable cases:

- Grounded answer with citations, usage, and provider model metadata.
- Out-of-range citations ignored and sentinel reply mapped to no-answer.
- Empty retrieval skips the model entirely.
- Missing model returns `503 LLM_NOT_CONFIGURED`.
- Blank and oversized questions rejected before retrieval.
- Context budget includes only sources that fit.
- Provider rate limits, application timeouts, outages, and invalid responses mapped to
  stable errors.
- End-to-end prompt contains retrieved document text and source metadata.

Live OpenAI chat remains unverified because no `OPENAI_API_KEY` is available. The
OpenAI profile and properties are configured but have not been exercised against the
live API.

### Live offline smoke checks (default profile)

The application was started with the default offline profile (no `ChatModel` bean) and
the existing indexed document `23`:

```text
GET /api/v1/health                       -> 200 UP
GET /api/v1/documents/23/index-status    -> consistent=true, 3 chunks, 3 points
POST /api/v1/documents/23/ask (relevant) -> 503 LLM_NOT_CONFIGURED
POST /api/v1/documents/23/ask (blank)    -> 400 INVALID_QUESTION
POST /api/v1/documents/23/ask (malformed)-> 400 INVALID_REQUEST
POST /api/v1/documents/23/ask (unrelated)-> 200 answered=false, resultCount=0,
                                            model was not called
```

This confirms that retrieval runs first, an unrelated question returns the fixed
no-answer response, and a relevant question cannot fabricate an answer when no chat
provider is configured. The application was stopped afterward; port 8080 is free.

### Key implementation files

| Area | Files |
|---|---|
| Configuration | `ChatProperties`, `application.properties`, `application-openai.properties` |
| API | `DocumentChatController`, `ChatAnswerRequest`, `ChatAnswerResponse`, `ChatCitationResponse`, `ChatUsageResponse`, `ChatRetrievalSummary` |
| Orchestration | `DocumentChatService` |
| Prompting | `RagPromptBuilder`, `prompts/rag-system.st`, `prompts/rag-user.st` |
| Failures | `LlmException`, `LlmFailures`, `ApiErrorCode`, `GlobalExceptionHandler` |
| Tests | `ChatPropertiesTest`, `RagPromptBuilderTest`, `LlmFailuresTest`, `DocumentChatServiceTest`, `DocumentChatControllerTest`, `DocumentChatIntegrationTest` |
| Docs | `docs/phase-5-rag-chat.md` |

No database migration was required; Phase 5 is stateless.

---

## Phase 4 — Qdrant indexing and retrieval

### Why this phase exists

Phase 3 stored one validated vector per chunk in MySQL, but storing vectors is not
retrieval. Phase 4 publishes those vectors to Qdrant, keeps repeated indexing
idempotent, and returns ranked passages with the citation metadata a future RAG prompt
needs. LLM answer generation is deliberately excluded from this phase.

### What was implemented

1. A pinned Qdrant **1.18.3** Docker service (`documind-qdrant`) on HTTP `6333` and
   gRPC `6334`, matching the Qdrant Java client used by Spring AI.
2. Explicit `QdrantClient` and `QdrantVectorStore` beans reusing the configured,
   provider-neutral `EmbeddingModel`.
3. `QdrantCollectionManager` creation and validation: vector size, `COSINE` distance,
   unnamed vectors, and keyword payload indexes for `userId`, `documentId`, and
   `embeddingSpace`.
4. Idempotent `VectorIndexingService`: delete old points for the document, then upsert
   the stored vectors in batches of 64 using stable chunk UUIDs. Indexing never calls
   the embedding provider again.
5. `INDEXED` status and `indexed_at` after every batch succeeds. A write failure
   deletes partial points best-effort, marks the document `FAILED`, and leaves MySQL
   data recoverable.
6. `POST /documents/{id}/reindex` to rebuild Qdrant points from MySQL.
7. `GET /documents/{id}/index-status` to compare the MySQL chunk count with the Qdrant
   point count.
8. `RetrievalService`: query validation, one explicit query embedding, mandatory
   `userId` filtering, optional ownership-checked `documentId` filtering, `topK`, and a
   cosine-similarity threshold.
9. `GET /documents/{id}/search` and `GET /search` with ranked chunks, filename, page
   number, score, and distance.
10. Stable problem responses for invalid queries and `topK`, non-indexed documents,
    Qdrant transport failures, and rejected writes.
11. 38 new tests, including idempotent reindex, tenant isolation, failure mapping, and
    an end-to-end upload through Qdrant search.

### API

Base path: `/api/v1`

| Method | Path | Purpose | Success |
|---|---|---|---|
| `POST` | `/documents` | Upload, extract, chunk, embed, and index a PDF | `201 Created` |
| `POST` | `/documents/{id}/reindex` | Rebuild Qdrant points from MySQL | `200` |
| `GET` | `/documents/{id}/index-status` | Compare MySQL chunks with Qdrant points | `200` |
| `GET` | `/documents/{id}/search?query=...&topK=...` | Search one owned document | `200` |
| `GET` | `/search?query=...&documentId=...&topK=...` | Search all owned documents | `200` |

A successful upload now ends in status `INDEXED` with a non-null `indexedAt`.

### Qdrant contract

| Setting | Local default | Production |
|---|---|---|
| Provider | `local` | `openai` |
| Model | `documind-local-hash-v1` | `text-embedding-3-small` |
| Dimensions | `1536` | `1536` |
| Distance | `COSINE` | `COSINE` |
| Collection | `documind_chunks_local_v1` | `documind_chunks_openai_v1` |

Qdrant is a derived index, not the source of truth. Points can always be rebuilt from
MySQL. A collection is never resized or reused for a different vector space; that
requires a new collection name and a full reindex.

Spring AI 2.1's Qdrant converter writes Java `Long` payload values as strings. To avoid
payload/filter type drift, `userId`, `documentId`, and `chunkId` are stored explicitly
as strings and filtered with keyword conditions. The API converts them back to numbers.

### Retrieval defaults and scoring

| Setting | Default | Meaning |
|---|---:|---|
| `topK` | `6` | Results returned when the request omits `topK` |
| Maximum `topK` | `20` | Hard request limit |
| Similarity threshold | `0.30` | Minimum cosine similarity |
| Maximum query length | `2000` | Query characters |

Cosine similarity measures the angle between the query vector and a chunk vector:

```text
cosine(a, b) = (a . b) / (||a|| * ||b||)
```

`score` is the cosine similarity (higher is better). `distance` is `1 - score` (lower
is better). The score is a ranking signal, not a calibrated probability. The local hash
provider matches shared words but does not understand synonyms; semantic retrieval
requires a real embedding model.

### Actual Phase 4 verification

Command:

```powershell
$env:JAVA_HOME='C:\Java\jdk-21'
.\mvnw.cmd clean test
```

Actual result:

```text
Tests run: 106, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

| Test class | Tests | Type |
|---|---:|---|
| `QdrantCollectionManagerTest` | 8 | Unit |
| `QdrantPropertiesTest` | 3 | Unit |
| `RetrievalPropertiesTest` | 4 | Unit |
| `VectorIndexingServiceTest` | 9 | Unit |
| `RetrievalServiceTest` | 8 | Unit |
| `DocumentUploadIntegrationTest` | 14 (was 8, +6) | Full context: MVC + MySQL + Qdrant + PDFBox |

The integration class uses the dedicated `documind_chunks_test_v1` collection and
deletes the current user's points after every test, because Qdrant writes are not
covered by the MySQL test transaction.

Live offline checks with Qdrant 1.18.3 and document `23`
(`documind-phase3-sample.pdf`, 3 pages, 3 chunks):

```text
POST /api/v1/documents/23/reindex        -> 200, status=INDEXED
GET  /api/v1/documents/23/index-status   -> expectedChunkCount=3, pointCount=3,
                                            consistent=true
```

Two additional reindex calls left `pointCount=3`, confirming idempotency.

| Check | Result |
|---|---|
| Search for `embedding maps text to a numeric vector similar meaning` | 1 hit, page 2, score `0.609994`, distance `0.390006` |
| Search for `quantum banana telescope` | `resultCount=0` at threshold `0.30` |
| Search document `4` (status `EXTRACTED`) | `409 DOCUMENT_NOT_INDEXED` |
| Qdrant collection | size `1536`, distance `Cosine` |
| Payload indexes | `userId`, `documentId`, `embeddingSpace` all `keyword` |

Live OpenAI semantic retrieval remains unverified because no `OPENAI_API_KEY` is
available in this environment.

### Key implementation files

| Area | Files |
|---|---|
| Configuration | `QdrantProperties`, `RetrievalProperties`, `QdrantConfiguration` |
| Collection lifecycle | `QdrantCollectionManager` |
| Indexing | `VectorIndexingService`, `DocumentIndexingSourceLoader`, `VectorMetadata` |
| Retrieval | `RetrievalService`, `RetrievalController` |
| DTOs | `RetrievalResponse`, `RetrievedChunkResponse`, `DocumentIndexStatusResponse` |
| Service integration | `DocumentService`, `DocumentRepository` |
| Failures | `VectorStoreFailures` and vector/search exception classes |
| API errors | `GlobalExceptionHandler`, `ApiErrorCode` |
| Tests | `QdrantCollectionManagerTest`, `VectorIndexingServiceTest`, `RetrievalServiceTest`, `DocumentUploadIntegrationTest` |
| Infra | `compose.yaml`, `application.properties` |
| Docs | `docs/phase-4-qdrant-retrieval.md` |

No Phase 4 schema migration was required; `V2__create_documents.sql` already contained
`indexed_at`.

---

## Phase 3 — Chunking and embeddings

### Why this phase exists

A whole PDF cannot be embedded as one useful retrieval unit. Chunking creates focused
passages with exact source pages, and embeddings turn each passage into a vector that
can later be compared by meaning. Phase 3 stops before Qdrant because indexing and
retrieval are separate steps.

### What was implemented

1. Token-aware chunking from persisted `document_pages` rows.
2. Page-local splitting so every chunk has an exact 1-based page number.
3. A global 0-based chunk index and stable UUID Qdrant point ID.
4. Configurable chunk size, overlap, minimum size, tokenizer, and chunk cap.
5. Spring AI `EmbeddingModel` integration behind a provider-neutral service.
6. OpenAI `text-embedding-3-small` (1536 dimensions) as the production choice.
7. An offline deterministic embedding adapter for tests and local development.
8. Strict vector validation: count, dimension, finiteness, and non-zero values.
9. Startup validation that refuses mismatched provider/model/dimension/collection
   configurations and a missing OpenAI key.
10. MySQL persistence for chunks and their embeddings, with vector-space audit columns.
11. A chunk inspection endpoint and 33 new tests.

### API

Base path: `/api/v1`

| Method | Path | Purpose | Success |
|---|---|---|---|
| `POST` | `/documents` | Upload a PDF, extract, chunk, and embed it | `201 Created` |
| `GET` | `/documents?page=0&size=20` | List documents | `200` |
| `GET` | `/documents/{id}` | Document metadata and status | `200` |
| `GET` | `/documents/{id}/pages?page=0&size=20` | Page-numbered extracted text | `200` |
| `GET` | `/documents/{id}/chunks?page=0&size=20` | Chunk text, page, token count, point ID | `200` |

A successful upload now ends in status `EMBEDDED` with a non-zero `chunkCount`.
Vectors are never exposed through the HTTP API.

### Chunking behavior

- Each page is split independently; chunks never cross page boundaries.
- Defaults: 800 tokens per chunk, 100 tokens of overlap, `cl100k_base` tokenizer.
- Blank pages are skipped. If no usable chunks exist, the request fails with
  `422 DOCUMENT_NO_CHUNKS`.
- More than 2,000 chunks per document fails with `422 DOCUMENT_TOO_MANY_CHUNKS`.
- The chunk text, character count, token count, SHA-256 content hash, and stable UUID
  are persisted.
- Spring AI 2.1's `TokenTextSplitter` was verified to preserve token overlap; no custom
  splitter was needed.

### Embedding behavior

- Ingestion depends only on Spring AI's `EmbeddingModel`.
- OpenAI is selected with the `openai` profile or
  `DOCUMIND_EMBEDDING_PROVIDER=openai`.
- The local adapter is selected by default so tests and startup work without an API key.
- The local adapter is **not semantic**; startup logs a warning and the documentation
  states that production retrieval must use a real model.
- Vectors are generated in configurable batches (default 16).
- Vectors are stored as compact big-endian float32 bytes (`1536 * 4 = 6144` bytes).
- Provider, model, dimension, and vector hash are stored beside every vector.
- A provider/model/dimension mismatch is a fail-fast startup error or a `500`, never a
  silent change to the vector space.

### Persistence

New migration: `V3__create_document_chunks.sql`.

**`document_chunks`**

| Column | Notes |
|---|---|
| `id` | Internal chunk ID |
| `document_id` | FK to `documents`, cascade delete |
| `chunk_index` | 0-based global order within the document |
| `page_number` | 1-based source PDF page |
| `content` | Chunk text (`LONGTEXT`) |
| `token_count` | Tokens measured with `cl100k_base` |
| `character_count` | Characters in the chunk |
| `content_hash` | SHA-256 of UTF-8 content |
| `qdrant_point_id` | Stable UUID for Phase 4 |
| `created_at`, `updated_at` | UTC timestamps |

Constraints: unique `(document_id, chunk_index)`, unique `qdrant_point_id`, index
`(document_id, page_number)`, and cascade delete from `documents`.

**`document_chunk_embeddings`**

| Column | Notes |
|---|---|
| `id` | Internal embedding ID |
| `chunk_id` | One-to-one FK to `document_chunks`, cascade delete |
| `provider` | `local` or `openai` |
| `model` | For example `text-embedding-3-small` |
| `dimensions` | Must equal the configured vector size |
| `vector` | Encoded float32 vector (`MEDIUMBLOB`) |
| `vector_hash` | SHA-256 of the encoded vector |
| `created_at`, `updated_at` | UTC timestamps |

The embedding vector is staged in MySQL in Phase 3 so Phase 4 can index it without
calling the provider again. Qdrant will remain a rebuildable derived index.

### Qdrant contract

| Setting | Value |
|---|---|
| Production collection | `documind_chunks_openai_v1` |
| Offline collection | `documind_chunks_local_v1` |
| Vector size | `1536` for the pinned OpenAI model |
| Distance | `COSINE` |
| Point ID | `document_chunks.qdrant_point_id` |
| Payload text field | `doc_content` (Spring AI default) |

Changing the model or dimension requires a new collection name and a full reindex. The
application rejects reuse of the default collection name with a non-default model or
dimension. The earlier architecture draft's `documind_chunks_v1` name was superseded by
provider-specific names to make accidental vector-space mixing harder.

### Key implementation files

| Area | Files |
|---|---|
| Configuration | `ChunkingProperties`, `EmbeddingProperties`, `LocalEmbeddingConfiguration`, `EmbeddingConfigurationValidator` |
| Chunking | `ChunkingService`, `ChunkDraft`, `TokenCounter` |
| Embedding | `EmbeddingService`, `LocalHashEmbeddingModel` |
| Vector helpers | `VectorCodec`, `VectorMetadata` |
| Domain | `DocumentChunk`, `DocumentChunkEmbedding`, `DocumentStatus` |
| Persistence | `DocumentChunkRepository`, `DocumentChunkEmbeddingRepository` |
| API | `DocumentChunkResponse`, `DocumentController` chunks endpoint |
| Migration | `V3__create_document_chunks.sql` |
| Configuration | `application.properties`, `application-openai.properties` |
| Docs | `docs/phase-3-chunking-embeddings.md` |
| Sample | `samples/documind-phase3-sample.pdf` |

---

## Actual Phase 3 verification

### Test run

Command:

```powershell
$env:JAVA_HOME='C:\Java\jdk-21'
.\mvnw.cmd -B clean test
```

Actual result:

```text
Tests run: 68, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

| Test class | Tests | Type |
|---|---:|---|
| `ChunkingServiceTest` | 4 | Unit |
| `ChunkingPropertiesTest` | 4 | Unit |
| `EmbeddingServiceTest` | 6 | Unit |
| `LocalHashEmbeddingModelTest` | 4 | Unit |
| `EmbeddingPropertiesTest` | 5 | Unit |
| `EmbeddingConfigurationValidatorTest` | 6 | Unit |
| `VectorCodecTest` | 2 | Unit |
| `DocumentControllerTest` | 4 | MVC slice |
| `HealthControllerTest` | 2 | MVC slice |
| `DocumentUploadIntegrationTest` | 8 | Full context: MVC + MySQL + PDFBox + embeddings + disk |
| `DocumindApplicationTests` | 1 | Full context |
| `PdfExtractionServiceTest` | 6 | Unit |
| `PdfUploadValidatorTest` | 8 | Unit |
| `LocalFileStorageTest` | 3 | Unit |
| `FilenameSanitizerTest` | 5 | Unit |

Phase 3 added 33 tests. The integration suite covers:

- one chunk per short page with exact page numbers;
- multiple overlapping chunks on one long page;
- global chunk indices and 1-based page numbers;
- persisted chunk counts and `EMBEDDED` status;
- persisted embeddings with provider, model, 1536 dimensions, 6,144 vector bytes;
- content and vector hashes;
- stable unique Qdrant point IDs;
- chunk endpoint responses without vector data;
- existing Phase 2 validation and storage behavior.

The integration class uses the real MySQL database and a temporary storage directory.
Its metadata changes are rolled back; temporary files are deleted after the class.

### Live offline upload

The application was started with the default local provider and the new
`documind-phase3-sample.pdf` was uploaded:

```text
POST /api/v1/documents -> 201 Created

id=23
filename=documind-phase3-sample.pdf
size=1600 bytes
status=EMBEDDED
pageCount=3
chunkCount=3
indexedAt=null
storageKey=2026/12/652891a0-1ce9-4778-847d-2d62f9165e97.pdf
```

`GET /api/v1/documents/23/chunks?size=10` returned:

| chunk | page | tokens | characters |
|---:|---:|---:|---:|
| 0 | 1 | 37 | 186 |
| 1 | 2 | 47 | 227 |
| 2 | 3 | 50 | 225 |

MySQL rows:

```text
document_chunks (id, chunk_index, page_number, token_count, character_count)
61, 0, 1, 37, 186
62, 1, 2, 47, 227
63, 2, 3, 50, 225

document_chunk_embeddings (provider, model, dimensions, vector_bytes)
local, documind-local-hash-v1, 1536, 6144
local, documind-local-hash-v1, 1536, 6144
local, documind-local-hash-v1, 1536, 6144
```

The application was stopped afterward; port 8080 is free and MySQL remains healthy.

### Fail-fast OpenAI check

The `openai` profile was started without a key. Startup failed before serving requests
with:

```text
documind.embedding.provider=openai requires OPENAI_API_KEY
(or spring.ai.openai.api-key) to be set.
```

Live OpenAI embedding calls remain unverified because no API key is available.

### Reproduction

```powershell
# Start MySQL
docker compose up -d

# Use JDK 21
$env:JAVA_HOME='C:\Java\jdk-21'
$env:Path="$env:JAVA_HOME\bin;$env:Path"

# Run tests
.\mvnw.cmd clean test

# Start with the offline provider (default)
.\mvnw.cmd spring-boot:run

# Upload the Phase 3 sample
curl.exe -X POST `
  -F "file=@samples/documind-phase3-sample.pdf;type=application/pdf" `
  http://localhost:8080/api/v1/documents

# Inspect chunks (replace 23 with the returned id)
Invoke-RestMethod "http://localhost:8080/api/v1/documents/23/chunks?size=10" |
  ConvertTo-Json -Depth 6

# Production-style OpenAI profile
$env:SPRING_PROFILES_ACTIVE='openai'
$env:OPENAI_API_KEY='sk-...'
.\mvnw.cmd spring-boot:run
```

---

## Phase 2 — Document management and extraction (completed)

### Delivered

- `POST /api/v1/documents` multipart upload with a `201 Created` response and
  `Location` header.
- Validation of empty files, size, extension, MIME type, `%PDF-` magic bytes, page
  count, encryption, and malformed PDFs.
- Synchronous Apache PDFBox `PDFTextStripper` extraction with `setSortByPosition(true)`.
- Persisted `document_pages` rows with 1-based page numbers and character counts.
- UUID-based local storage under `data/uploads`; client filenames are display-only.
- Duplicate detection per user using SHA-256.
- A local demo user (`demo@documind.local`) until Phase 7 authentication.
- Document list, metadata, and page inspection endpoints.
- RFC 9457 problem responses with stable error codes.
- 35 passing tests at Phase 2 completion.

### Validation and error behavior

| Check | Behavior |
|---|---|
| Empty file | `400 FILE_EMPTY` |
| File larger than 20 MB | `400 FILE_TOO_LARGE` (container limit may return `413`) |
| Filename missing | `400 INVALID_FILENAME` |
| Extension not `.pdf` | `400 UNSUPPORTED_FILE_TYPE` |
| Wrong content type | `400 UNSUPPORTED_FILE_TYPE` |
| Missing `%PDF-` header | `400 UNSUPPORTED_FILE_TYPE` |
| Password-protected PDF | `422 PDF_ENCRYPTED` |
| Malformed/truncated PDF | `422 PDF_MALFORMED` |
| More than 200 pages | `422 PDF_TOO_MANY_PAGES` |
| No extractable text | `422 PDF_TEXT_EMPTY` |
| Duplicate bytes for the same user | `409 DUPLICATE_DOCUMENT` |

### Phase 2 persistence

| Table | Purpose |
|---|---|
| `documents` | Owner, filename, storage key, size, SHA-256, page/chunk counts, status |
| `document_pages` | 1-based page text and character counts |

Phase 3 adds `document_chunks` and `document_chunk_embeddings`; the `documents.status`
lifecycle is now `UPLOADED -> PROCESSING -> EXTRACTED -> EMBEDDED -> INDEXED`, with
`FAILED` and `DELETING` reserved.

The original Phase 2 demo document (ID 4, status `EXTRACTED`) remains in MySQL and its
file remains under `data/uploads`.

---

## Phase 1 foundation (completed)

| Area | Delivered |
|---|---|
| Skeleton | Spring Boot 4.2.0, Java 21, Maven Wrapper |
| Dependencies | Web MVC, validation, JPA, Flyway, MySQL, Actuator |
| Database | MySQL 8.4.13 on port 3308, Flyway V1 |
| Health | `GET /api/v1/health` and `/actuator/health` |
| Errors | RFC 9457 `application/problem+json` |
| Tests | MVC slice and full-context tests |

Phase 1 finished with 3 passing tests and both health endpoints returning `UP`.

---

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3308/documind?...` | JDBC URL |
| `DB_USERNAME` | `documind` | Database user |
| `DB_PASSWORD` | `documind` | Database password |
| `DB_POOL_SIZE` | `10` | Hikari maximum pool size |
| `DOCUMIND_STORAGE_DIR` | `data/uploads` | Local upload root |
| `DOCUMIND_MAX_FILE_SIZE` | `20MB` | Application and multipart file limit |
| `DOCUMIND_MAX_REQUEST_SIZE` | `21MB` | Multipart request limit |
| `DOCUMIND_MAX_PAGES` | `200` | Maximum PDF page count |
| `DOCUMIND_CHUNK_SIZE_TOKENS` | `800` | Target chunk size in tokens |
| `DOCUMIND_CHUNK_OVERLAP_TOKENS` | `100` | Token overlap between adjacent chunks |
| `DOCUMIND_CHUNK_MIN_CHARS` | `350` | Punctuation-boundary optimization threshold |
| `DOCUMIND_CHUNK_MIN_EMBED_LENGTH` | `20` | Minimum chunk length in characters |
| `DOCUMIND_MAX_CHUNKS` | `2000` | Maximum chunks per document |
| `DOCUMIND_CHUNK_ENCODING` | `cl100k_base` | jtokkit tokenizer |
| `DOCUMIND_EMBEDDING_PROVIDER` | `local` | `local` or `openai` |
| `DOCUMIND_EMBEDDING_MODEL` | provider default | `documind-local-hash-v1` or `text-embedding-3-small` |
| `DOCUMIND_EMBEDDING_DIMENSIONS` | `1536` | Must match the Qdrant collection size |
| `DOCUMIND_EMBEDDING_BATCH_SIZE` | `16` | Chunks per embedding request |
| `DOCUMIND_QDRANT_COLLECTION` | provider-specific `_v1` | Vector collection name |
| `DOCUMIND_QDRANT_DISTANCE` | `COSINE` | Only COSINE is accepted |
| `QDRANT_HOST` | `localhost` | Qdrant gRPC host |
| `QDRANT_PORT` | `6334` | Qdrant gRPC port |
| `QDRANT_USE_TLS` | `false` | Enable TLS for Qdrant |
| `QDRANT_API_KEY` | unset | Qdrant API key, if enabled |
| `QDRANT_TIMEOUT_SECONDS` | `10` | Qdrant request timeout |
| `QDRANT_UPSERT_BATCH_SIZE` | `64` | Points per upsert batch |
| `QDRANT_INITIALIZE_SCHEMA` | `true` | Create the collection if missing |
| `QDRANT_CREATE_PAYLOAD_INDEXES` | `true` | Create filter indexes |
| `DOCUMIND_RETRIEVAL_TOP_K` | `6` | Default result count |
| `DOCUMIND_RETRIEVAL_MAX_TOP_K` | `20` | Maximum allowed `topK` |
| `DOCUMIND_RETRIEVAL_SIMILARITY_THRESHOLD` | `0.30` | Minimum cosine similarity |
| `DOCUMIND_RETRIEVAL_MAX_QUERY_LENGTH` | `2000` | Maximum query characters |
| `DOCUMIND_CHAT_PROVIDER` | `none` | `none` disables chat; `openai` enables it |
| `DOCUMIND_CHAT_MODEL` | `gpt-6-luna` | Chat model ID |
| `DOCUMIND_CHAT_MAX_CONTEXT_TOKENS` | `6000` | Source-context token budget |
| `DOCUMIND_CHAT_REQUEST_TIMEOUT` | `30s` | Application-level model call timeout |
| `DOCUMIND_CHAT_MAX_OUTPUT_TOKENS` | `800` | Maximum answer tokens |
| `DOCUMIND_CHAT_MAX_RETRIES` | `2` | OpenAI client retry count |
| `OPENAI_API_KEY` | unset | Required when the OpenAI provider is selected |
| `SPRING_PROFILES_ACTIVE` | unset | Use `openai` for OpenAI chat and embeddings |
| `SERVER_PORT` | `8080` | HTTP port |

`.env` is imported optionally; real environment variables take precedence. Do not
commit `.env` or API keys.

---

## Known limitations

- No authentication or authorization yet; every request acts as the local demo user.
- Uploads are limited to digital PDFs with selectable text; no OCR.
- Ingestion, chunking, embedding, and Qdrant indexing are synchronous, so a large PDF
  blocks the upload request.
- The offline embedding provider is deterministic but not semantic. Production
  retrieval requires OpenAI or another compatible real embedding model.
- Live OpenAI embeddings, semantic retrieval, and chat are unverified until an API key
  is supplied.
- RAG reduces hallucinations but does not eliminate them. Retrieval can miss evidence,
  similarity scores are not calibrated confidence, and the model can misread or ignore
  context.
- Prompt injection from document text cannot be fully prevented.
- Citation `cited=true` records that the answer referenced a source, not that the source
  supports the claim. Citation verification is a later evaluation concern.
- The chat endpoint is stateless: no conversation history, follow-up context, or
  message persistence yet.
- Chat responses are not streamed; the request waits for the full answer.
- The provider call has an application-level timeout, but the remote request may
  continue and bill after the client stops waiting.
- The context budget uses `cl100k_base`; the provider tokenizer may differ slightly.
- Chunk size and overlap are global settings, not per document type.
- Page-local chunking preserves exact citations but cannot merge a sentence across a
  page boundary.
- No delete, download, chat, or full-text search endpoints yet. The Qdrant
  delete-by-`documentId` path is ready for a future delete endpoint.
- The `0.30` similarity threshold and `topK=6` default are starting points, not tuned
  values.
- Qdrant is a derived index. A full reindex is required after changing the embedding
  model, dimensions, or distance.
- MySQL and local disk have no distributed transaction; failed persistence triggers
  best-effort file cleanup. A reconciliation job is future work.

---

## Next phase

Phase 6 adds streaming and conversation UX on top of the Phase 5 RAG core:

1. Conversation and message tables.
2. Conversation-scoped document selection with ownership checks.
3. Persisted user questions, assistant answers, citations, and token usage.
4. Follow-up questions with bounded conversation history.
5. Streaming answer delivery, if the chosen provider supports it.
6. End-to-end tests for multi-turn retrieval and history limits.

Phase 7 remains authentication and real multi-tenancy; Phase 5 uses the local demo user
and must not be exposed as a public multi-user service.


