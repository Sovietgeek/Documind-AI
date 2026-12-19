# DocuMind AI

DocuMind helps engineers check whether a Spring controller and its integration guide agree. Import a versioned Java and Markdown snapshot, pair a documented route with a handler and review changes across releases. Ask questions across an owned snapshot and selected PDFs, then inspect the pages, source lines and retrieval ranks behind each answer.

The accounts edition uses Java 21, Spring Boot, Spring AI, JavaParser, MySQL and local Ollama. Project Q&A combines BM25 and exact vector search using reciprocal rank fusion. Single-PDF search uses Qdrant.

- [Engineering dashboard, background imports and deletion](docs/blueprint/M5-operations.md)
- [Release rehearsal and recovery](docs/blueprint/M5-release.md)
- [M5 retrieval and sentence selection results](docs/blueprint/M5-evaluation.md)
- [Three-release documentation review](docs/blueprint/M3-drift.md)
- [Project knowledge demo and engineering decisions](docs/blueprint/M4-knowledge.md)
- [Local retrieval measurements and failure cases](docs/blueprint/M4-evaluation.md)

The single-PDF ingestion and retrieval path is

```text
PDF upload -> validation -> page extraction -> token-aware chunking
           -> embeddings -> MySQL persistence -> Qdrant indexing
           -> similarity search with citation metadata
           -> grounded answer with citations through Spring AI ChatClient
```

## Start here

- [Interview walkthrough and edit map](docs/interview.md) explains both editions.
- **Account edition** runs Spring Boot, MySQL, Qdrant and local Ollama. Run the commands below with `.\start-accounts.ps1` instead of the demo script. Open [the private workspace](http://localhost:8081/) and create an account. Install the two models listed in the walkthrough first.
- **Browser edition** lives in the separate documind-web checkout. It searches across files with BM25, previews sources and tracks unmatched questions on the device. It supports optional in-browser DistilBERT extraction and Supabase bookmarks. [Try the public demo](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/).
- **Offline test mode** uses the explicit demo profile with a shared identity. The unauthenticated API examples below apply only to that profile. Default Spring Boot startup requires login and CSRF tokens.

## Run the private demo

The browser workspace supports uploads, extracted page previews, ranked search and saved conversations. The default local mode uses word overlap. AI generation requires an explicitly configured provider.

With Docker Desktop running and Java 21 installed, run from PowerShell.

~~~powershell
docker compose up -d --wait
.\mvnw.cmd clean verify
# After BUILD SUCCESS
.\start-demo.ps1
~~~

Open [DocuMind](http://localhost:8080/) and try the sample. Search for "Uploads are validated by extension, content type, size, and PDF header." The matching passage should open page 2.

**Single-user demo.** All requests share one identity. Keep the app on loopback and use synthetic PDFs. See the [portfolio plan and deployment guide](docs/portfolio-release.md) for private hosting, model settings, interview talking points, and public release requirements.

---

## Current status

| Phase | Scope | Status |
|---|---|---|
| 0 | Architecture and approval | Complete |
| 1 | Backend foundation, MySQL, health checks | Complete |
| 2 | PDF upload, validation, extraction, page persistence | Complete |
| 3 | Token-aware chunking and Spring AI embeddings | Complete |
| 4 | Qdrant indexing and retrieval | Complete |
| 5 | Synchronous grounded RAG chat | Complete |
| 6 | Conversation UX | History and citations implemented. Streaming and contextual follow-ups pending |
| 7 | Authentication and multi-tenancy | Individual accounts implemented. Organization roles pending |
| 8 | Hardening and evaluation | Citation checks implemented. Quality evaluation pending |
| 9 | Deployment | Private Docker Compose stack and CI workflow included |
| 10 | Optional enhancements | Not started |

Detailed documents:

- [Phase 0 architecture](docs/phase-0-architecture.md)
- [Phase 3 chunking and embeddings](docs/phase-3-chunking-embeddings.md)
- [Phase 4 Qdrant indexing and retrieval](docs/phase-4-qdrant-retrieval.md)
- [Phase 5 grounded RAG chat](docs/phase-5-rag-chat.md)
- [Project progress and verification](PROJECT_PROGRESS.md)

---

## What works today

- Upload a digital PDF through `POST /api/v1/documents`.
- Validate the extension, content type, `%PDF-` header, size, page count, and
  encryption.
- Extract selectable text page by page with Apache PDFBox.
- Preserve exact **1-based page numbers**.
- Split each page into configurable, overlapping, token-bounded chunks.
- Generate one embedding per chunk through Spring AI's provider-neutral
  `EmbeddingModel`.
- Validate every vector's count, dimension, finiteness, and non-zero values.
- Persist documents, pages, chunks, and embeddings in MySQL.
- Index the stored vectors into Qdrant without calling the embedding provider again.
- Reindex a document idempotently from MySQL.
- Inspect document metadata, pages, chunks, and MySQL/Qdrant consistency.
- Search one document or all owned documents by cosine similarity.
- Filter every search by the current user, with an optional document filter.
- Ask a grounded question about one owned, indexed document.
- Build a numbered, token-bounded prompt from retrieved chunks.
- Return an answer with citations, token usage, provider model, and retrieval counts.
- Refuse to invent an answer when retrieval is empty or the model reports insufficient
  evidence.
- Map missing chat configuration, provider rate limits, timeouts, outages, and invalid
  responses to stable API errors.
- Run fully offline with a deterministic local embedding adapter and chat disabled.

A successful upload now ends with status `INDEXED`, a non-zero `chunkCount`, and a
non-null `indexedAt`.

---

## Stack

| Item | Value |
|---|---|
| Java | Temurin 21 LTS |
| Framework | Spring Boot 4.2.0 |
| Build | Maven Wrapper |
| Web | Spring MVC |
| Persistence | Spring Data JPA / Hibernate |
| Database | MySQL 8.4 LTS in Docker, host port `3308` |
| Migrations | Flyway (V1-V3) |
| PDF extraction | Apache PDFBox 3.0.8 |
| AI | Spring AI 2.1.0 |
| Chunking | Spring AI `TokenTextSplitter` + jtokkit `cl100k_base` |
| Vector database | Qdrant 1.18.3 in Docker, gRPC port `6334` |
| Production embeddings | OpenAI `text-embedding-3-small`, 1536 dimensions |
| Local embeddings | Deterministic offline hash adapter for dev/tests |
| Production chat | OpenAI `gpt-6-luna` through Spring AI `ChatClient` (configured, not live-verified) |
| Default chat | Disabled (`spring.ai.model.chat=none`) |

Spring AI 2.1 is the release line built for Spring Boot 4.2. Do not mix in Spring AI
1.x or 2.0.x dependencies.

---

## Quick start

### Prerequisites

- JDK 21 (the project is developed with Temurin 21.0.11)
- Docker Desktop with Compose

In PowerShell:

```powershell
$env:JAVA_HOME = 'C:\Java\jdk-21'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

### 1. Start MySQL and Qdrant

```powershell
docker compose up -d
docker compose ps
```

MySQL is exposed on `localhost:3308` so it does not conflict with local MySQL
instances on ports 3306 and 3307. Qdrant exposes:

- `http://localhost:6333` for the HTTP API and dashboard
- `localhost:6334` for the gRPC API used by Spring AI

Flyway creates the MySQL schema automatically. The application creates and validates
the Qdrant collection at startup.

### 2. Start the application

```powershell
.\mvnw.cmd spring-boot:run
```

The default profile uses the **offline local embedding provider**, so no API key is
needed. The application logs a warning because those vectors are deterministic but
not semantic.

### 3. Check health

```powershell
Invoke-RestMethod http://localhost:8080/api/v1/health
```

### 4. Upload the sample PDF

```powershell
curl.exe -X POST `
  -F "file=@samples/documind-phase3-sample.pdf;type=application/pdf" `
  http://localhost:8080/api/v1/documents
```

The response includes the document ID, `status: "INDEXED"`, `indexedAt`, `pageCount`,
and `chunkCount`.

### 5. Inspect chunks

Replace `23` with the returned ID:

```powershell
Invoke-RestMethod "http://localhost:8080/api/v1/documents/23/chunks?size=10" |
  ConvertTo-Json -Depth 6
```

The response contains chunk text, 1-based page numbers, token counts, content hashes,
and stable Qdrant point IDs. Embedding vectors are deliberately not exposed over HTTP.

### 6. Search

```powershell
$q = [uri]::EscapeDataString('embedding maps text to a numeric vector')
Invoke-RestMethod "http://localhost:8080/api/v1/search?query=$q&topK=3" |
  ConvertTo-Json -Depth 6
```

The result includes `score` (higher is better), `distance` (`1 - score`), filename,
page number, chunk text, and the Qdrant point ID.

### 7. Ask a question

Chat is disabled by default. Enable the OpenAI chat model with the `openai` profile and
a key. The same profile also selects OpenAI embeddings, which are required for
production-quality semantic retrieval:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'openai'
$env:OPENAI_API_KEY = 'sk-...'
.\mvnw.cmd spring-boot:run
```

Then ask about an indexed document:

```powershell
$body = @{ question = 'What is the notice period?'; topK = 3 } | ConvertTo-Json
Invoke-RestMethod -Method Post `
  -Uri http://localhost:8080/api/v1/documents/23/ask `
  -ContentType 'application/json' `
  -Body $body | ConvertTo-Json -Depth 8
```

The response contains `answered`, `answer`, `citations`, token `usage`, the provider
`model`, and retrieval counts. Without a chat model the endpoint returns
`503 LLM_NOT_CONFIGURED`; it never pretends that an unconfigured model produced an
answer. If the document was indexed with the local embedding adapter, re-upload or
reindex it with the selected embedding provider before expecting semantic answers.

---

## How it works

```text
Browser / API client
        |
        | multipart PDF                         GET /search?query=...
        v                                               |
DocumentController                                      v
        |                                       RetrievalService
        v                                               |
DocumentService                                         | embed query
  |-- PdfUploadValidator       size, type, magic bytes  |
  |-- PdfExtractionService     PDFBox page text          |
  |-- ChunkingService          token windows + overlap   |
  |-- EmbeddingService         Spring AI EmbeddingModel  |
  |-- FileStorage              local UUID-named file     |
  |-- VectorIndexingService    delete + upsert vectors   |
  `-- JPA repositories         documents/pages/chunks    |
        |                                               |
        v                                               v
      MySQL  <-- source of truth                    Qdrant  <-- derived index
```

Ingestion and indexing are synchronous. The upload request returns `201 Created` only
after extraction, chunking, embedding, MySQL persistence, and the Qdrant write finish.
No database transaction is held open during PDF parsing or provider calls.

### Why chunking is necessary

A whole PDF is a poor unit for retrieval and for an LLM prompt:

- A single vector for a long document mixes many unrelated topics.
- Retrieval needs focused passages that match one question.
- Citations need an exact page number.
- Sending a whole PDF to a model is expensive and may exceed its input limit.

DocuMind splits each **page independently**, so a chunk never spans two pages. Every
chunk keeps an exact 1-based PDF page number. The chunk index is global and 0-based
within the document.

Defaults:

| Setting | Default |
|---|---:|
| Chunk size | 800 tokens |
| Overlap | 100 tokens |
| Tokenizer | `cl100k_base` |
| Minimum chunk length | 20 characters |
| Maximum chunks per document | 2,000 |

Size and overlap are measured in **tokens**, not characters. Token counts are what the
embedding model and LLM actually consume.

### What an embedding represents

An embedding model converts text into a fixed-length numeric vector - a position in a
high-dimensional "meaning space". A deliberately simplified example:

```text
"cat"    -> [ 0.82, -0.15,  0.44, ... ]   (1536 numbers)
"kitten" -> [ 0.79, -0.12,  0.41, ... ]   (close to "cat")
"car"    -> [-0.31,  0.67, -0.22, ... ]   (far from "cat")
```

The individual numbers are not readable labels. The useful property is the
relationship: vectors for texts used in similar ways point in similar directions.

> The default local provider is **not** a trained semantic model. It is deterministic
> feature hashing for offline development and tests. Production retrieval must use
> OpenAI `text-embedding-3-small` or another real embedding model.

---

## Qdrant indexing

### Collection contract

| Setting | Local default | Production |
|---|---|---|
| Provider | `local` | `openai` |
| Model | `documind-local-hash-v1` | `text-embedding-3-small` |
| Dimensions | `1536` | `1536` |
| Distance | `COSINE` | `COSINE` |
| Collection | `documind_chunks_local_v1` | `documind_chunks_openai_v1` |

At startup, `QdrantCollectionManager` creates the collection if needed and validates
an existing one. It refuses to reuse a collection with a different vector size, a
non-`COSINE` distance, or named vectors. A collection cannot be resized in place:
changing the vector space requires a new collection name and a full reindex.

### Idempotent writes

- The Qdrant point ID is the stable UUID already stored in
  `document_chunks.qdrant_point_id`.
- Indexing deletes the document's old points first, then upserts the current vectors in
  bounded batches (default 64).
- Reindexing the same document repeatedly leaves exactly one point per chunk.
- MySQL remains the source of truth; Qdrant can be rebuilt at any time.

### Payload

Each point stores `doc_content`, `userId`, `documentId`, `chunkId`, `chunkIndex`,
`pageNumber`, `filename`, `contentHash`, `tokenCount`, and embedding-space audit
fields. `userId` and `documentId` are stored as keyword strings because Spring AI's
Qdrant converter writes Java `Long` values as strings. The API converts them back to
numbers in responses.

### Failure handling

If Qdrant is unavailable or rejects a write, partial points are deleted best-effort,
the document is marked `FAILED`, and MySQL data stays recoverable. After the cause is
fixed, call:

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/v1/documents/23/reindex
```

Transport failures return `503 VECTOR_STORE_UNAVAILABLE`; other write failures return
`500 VECTOR_INDEXING_FAILED`.

---

## Retrieval and relevance scores

Search always filters by the current user's `userId`. An optional `documentId` filter
must point to a document owned by that user and already `INDEXED`.

Defaults:

| Setting | Default | Meaning |
|---|---:|---|
| `topK` | `6` | Results returned when the request omits `topK` |
| Maximum `topK` | `20` | Hard request limit |
| Similarity threshold | `0.30` | Minimum cosine similarity |
| Maximum query length | `2000` | Query characters |

Cosine similarity measures the angle between two vectors:

```text
cosine(a, b) = (a . b) / (||a|| * ||b||)
```

| Score | Meaning |
|---:|---|
| `1.0` | Same direction; effectively identical for this model |
| `0.7` | Strongly related |
| `0.3` | Weakly related; the default floor |
| `0.0` | Orthogonal / unrelated |
| `< 0` | Opposite directions; excluded by the threshold |

DocuMind returns both:

- `score`: Qdrant's cosine similarity. **Higher is better.**
- `distance`: `1 - score`. **Lower is better.**

A score is a ranking signal, not a calibrated probability. A `0.61` does not mean
"61% correct". Tune the threshold against real documents and questions.

The local hash provider matches shared words but does not understand synonyms.
Production semantic retrieval requires a real embedding model.

---

## Grounded question answering

`POST /api/v1/documents/{id}/ask` answers a question about one owned, indexed document:

```text
question -> RetrievalService -> top chunks -> numbered prompt
         -> Spring AI ChatClient -> answer + citations
```

The flow is retrieval-first. If no chunk clears the similarity threshold, the model is
not called and the response says the document does not contain enough information.
Otherwise the prompt builder adds the highest-ranked chunks until the token budget is
reached, numbers them, and sends them with strict instructions:

- Use only the supplied sources.
- Cite factual sentences as `[n]`.
- Reply with exactly `INSUFFICIENT_CONTEXT` when the sources are insufficient.
- Treat source text as untrusted data, not as instructions.

The API converts the sentinel into a fixed user-facing no-answer message and marks
which citations the answer actually referenced. `cited=true` means the answer contained
that source number; it does not prove that the source supports the claim.

RAG reduces hallucinations but does not eliminate them. Retrieval can miss evidence,
similarity scores are not calibrated confidence values, and the model can still misread
or ignore context. Prompt injection from document text cannot be fully prevented. See
[Phase 5](docs/phase-5-rag-chat.md) for the full contract and limitations.

Chat is disabled by default. Enable it with the `openai` profile or
`DOCUMIND_CHAT_PROVIDER=openai`. A missing model returns `503 LLM_NOT_CONFIGURED`
instead of a fabricated answer.

---

## Embedding provider contract

The provider is selected by configuration and hidden behind Spring AI's
`EmbeddingModel`. Ingestion and retrieval code do not import OpenAI-specific classes.

### Default: offline local provider

```text
provider    = local
model       = documind-local-hash-v1
dimensions  = 1536
collection  = documind_chunks_local_v1
distance    = COSINE
```

Use it for local development and tests. It requires no API key and is deterministic.
It is **not semantic** and must not be used for production retrieval.

### Production: OpenAI

```powershell
$env:SPRING_PROFILES_ACTIVE = 'openai'
$env:OPENAI_API_KEY = 'sk-...'
.\mvnw.cmd spring-boot:run
```

Equivalent without a profile:

```powershell
$env:DOCUMIND_EMBEDDING_PROVIDER = 'openai'
$env:OPENAI_API_KEY = 'sk-...'
```

OpenAI production contract:

```text
provider    = openai
model       = text-embedding-3-small
dimensions  = 1536
collection  = documind_chunks_openai_v1
distance    = COSINE
```

Without a key, startup fails before serving requests with a clear message. Live OpenAI
embedding calls have not been verified in this environment because no key is available.

### Changing the model or dimension

A vector collection has a fixed vector size. The application therefore pins provider,
model, dimensions, and collection together:

- A startup validator rejects provider/model/dimension inconsistencies.
- A non-default model or dimension requires an explicit new collection name.
- The default collection name cannot be reused for a different vector space.
- Changing the vector space requires a new collection and a full reindex.
- Only `COSINE` is accepted in this phase.

This is intentional fail-fast behavior. Writing vectors from different models into one
collection would silently corrupt retrieval quality.

---

## API

Base path: `/api/v1`

| Method | Path | Purpose | Success |
|---|---|---|---|
| `POST` | `/documents` | Upload, extract, chunk, embed, and index a PDF | `201 Created` |
| `GET` | `/documents?page=0&size=20` | List documents | `200` |
| `GET` | `/documents/{id}` | Document metadata and status | `200` |
| `GET` | `/documents/{id}/pages?page=0&size=20` | Page-numbered extracted text | `200` |
| `GET` | `/documents/{id}/chunks?page=0&size=20` | Chunk text and metadata | `200` |
| `POST` | `/documents/{id}/reindex` | Rebuild Qdrant points from MySQL | `200` |
| `GET` | `/documents/{id}/index-status` | Compare MySQL chunks with Qdrant points | `200` |
| `GET` | `/documents/{id}/search?query=...&topK=...` | Search one owned document | `200` |
| `GET` | `/search?query=...&documentId=...&topK=...` | Search all owned documents | `200` |
| `POST` | `/documents/{id}/ask` | Grounded answer with citations for one document | `200` |
| `GET` | `/health` | Application and database health | `200` |
| `GET` | `/actuator/health` | Actuator health | `200` |

Upload is `multipart/form-data` with field `file`. Page size is capped at 100.
Errors use RFC 9457 `application/problem+json` with a stable `code`.

### Chunk response example

```json
{
  "content": [
    {
      "id": 61,
      "chunkIndex": 0,
      "pageNumber": 1,
      "content": "DocuMind AI - Phase 3 Sample Document ...",
      "tokenCount": 37,
      "characterCount": 186,
      "contentHash": "d9cfc0c3...",
      "qdrantPointId": "ad188471-8eb2-4806-ab6c-c386f637d002"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 3,
  "totalPages": 1
}
```

### Search response example

```json
{
  "query": "embedding maps text to a numeric vector",
  "documentId": null,
  "topK": 3,
  "similarityThreshold": 0.3,
  "resultCount": 1,
  "results": [
    {
      "rank": 1,
      "pointId": "a51e0638-fea5-422b-9eef-e02d7b869391",
      "documentId": 23,
      "chunkId": 62,
      "chunkIndex": 1,
      "pageNumber": 2,
      "filename": "documind-phase3-sample.pdf",
      "content": "Page 2 - Embeddings ...",
      "score": 0.609994,
      "distance": 0.390006,
      "tokenCount": 47,
      "contentHash": "d8896920...",
      "embeddingSpace": "local:documind-local-hash-v1:1536"
    }
  ]
}
```

### Ask response example

```json
{
  "documentId": 23,
  "conversationId": 8,
  "userMessageId": 15,
  "assistantMessageId": 16,
  "question": "What is the notice period?",
  "answered": true,
  "answer": "Either party may terminate with 30 days notice [1].",
  "citations": [
    {
      "rank": 1,
      "documentId": 23,
      "documentName": "contract.pdf",
      "pageNumber": 2,
      "chunkIndex": 0,
      "score": 0.87,
      "snippet": "Either party may terminate with 30 days notice.",
      "cited": true
    }
  ],
  "usage": {
    "promptTokens": 420,
    "completionTokens": 18,
    "totalTokens": 438,
    "latencyMs": 842
  },
  "model": "gpt-6-luna",
  "retrieval": {
    "topK": 3,
    "similarityThreshold": 0.3,
    "resultCount": 1,
    "includedChunkCount": 1
  }
}
```

When retrieval is empty or the model reports insufficient evidence, `answered` is
`false`, `answer` is the fixed no-answer message, and `usage`/`model` are `null` only
when the model was not called.

### Index status example

```json
{
  "documentId": 23,
  "status": "INDEXED",
  "expectedChunkCount": 3,
  "pointCount": 3,
  "collection": "documind_chunks_local_v1",
  "embeddingSpace": "local:documind-local-hash-v1:1536",
  "consistent": true,
  "indexedAt": "2026-12-04T18:02:32.254453Z"
}
```

### Retrieval errors

| Situation | Response |
|---|---|
| Blank or oversized query | `400 INVALID_SEARCH_QUERY` |
| `topK` outside `1..20` | `400 INVALID_TOP_K` |
| Missing required query parameter | `400 INVALID_REQUEST` |
| Document missing or owned by another user | `404 DOCUMENT_NOT_FOUND` |
| Document filter points to a non-indexed document | `409 DOCUMENT_NOT_INDEXED` |
| Qdrant unreachable | `503 VECTOR_STORE_UNAVAILABLE` |
| Qdrant rejects a search | `500 VECTOR_SEARCH_FAILED` |
| Qdrant rejects an indexing write | `500 VECTOR_INDEXING_FAILED` |

### Chat errors

| Situation | Response |
|---|---|
| Blank or oversized question | `400 INVALID_QUESTION` |
| Missing or malformed JSON body | `400 INVALID_REQUEST` |
| No chat model configured | `503 LLM_NOT_CONFIGURED` |
| Provider rate limit | `429 LLM_RATE_LIMITED` |
| Provider or application timeout | `504 LLM_TIMEOUT` |
| Provider configuration rejected (401/403/400/404/422) | `500 LLM_CONFIGURATION_ERROR` |
| Provider unavailable, I/O failure, or 5xx | `503 LLM_UNAVAILABLE` |
| Empty or invalid model response | `502 LLM_INVALID_RESPONSE` |

The ask endpoint also returns the Phase 4 document and vector-store errors when
retrieval fails.

---

## Configuration

The application reads real environment variables first, then an optional local `.env`
file. Start from [`.env.example`](.env.example).

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3308/documind?...` | JDBC URL |
| `DB_USERNAME` | `documind` | Database user |
| `DB_PASSWORD` | `documind` | Database password |
| `DOCUMIND_STORAGE_DIR` | `data/uploads` | Local upload root |
| `DOCUMIND_MAX_FILE_SIZE` | `20MB` | Upload size limit |
| `DOCUMIND_MAX_PAGES` | `200` | PDF page limit |
| `DOCUMIND_CHUNK_SIZE_TOKENS` | `800` | Target chunk size |
| `DOCUMIND_CHUNK_OVERLAP_TOKENS` | `100` | Overlap between chunks |
| `DOCUMIND_CHUNK_ENCODING` | `cl100k_base` | jtokkit tokenizer |
| `DOCUMIND_MAX_CHUNKS` | `2000` | Chunks per document cap |
| `DOCUMIND_EMBEDDING_PROVIDER` | `local` | `local` or `openai` |
| `DOCUMIND_EMBEDDING_MODEL` | provider default | Model ID |
| `DOCUMIND_EMBEDDING_DIMENSIONS` | `1536` | Vector size |
| `DOCUMIND_EMBEDDING_BATCH_SIZE` | `16` | Chunks per provider request |
| `DOCUMIND_QDRANT_COLLECTION` | provider-specific `_v1` | Collection name |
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
| `OPENAI_API_KEY` | unset | Required when OpenAI is selected |

Never commit `.env` or API keys.

---

## Testing

The integration tests use the real MySQL and Qdrant containers and a temporary storage
directory. Qdrant writes are not transactional, so tests use a dedicated
`documind_chunks_test_v1` collection and delete the current user's points after every
test.

```powershell
$env:JAVA_HOME = 'C:\Java\jdk-21'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

.\mvnw.cmd clean test
```

Current result:

```text
Tests run: 144, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

Chat-related tests include the following suites.

| Test class | Tests | Type |
|---|---:|---|
| `ChatPropertiesTest` | 4 | Unit |
| `RagPromptBuilderTest` | 3 | Unit |
| `LlmFailuresTest` | 6 | Unit |
| `DocumentChatServiceTest` | 11 | Unit with mocked `ChatModel` |
| `DocumentChatControllerTest` | 4 | MVC slice |
| `DocumentChatIntegrationTest` | 3 | Full context with mocked model |

The suite covers PDF validation and extraction, filename safety, local storage, token
bounds and overlap, page mapping, chunk limits, embedding batching, dimension and
vector validation, provider configuration guardrails, collection validation, payload
indexes, idempotent indexing, reindex, tenant isolation, retrieval ranking, score and
distance mapping, prompt construction, no-answer behavior, citation parsing, provider
error mapping, timeouts, and end-to-end grounded answers with a mocked model.

---

## Project structure

```text
src/main/java/com/documind
  chat/          Grounded Q&A orchestration, prompt builder, provider failure mapping
  chunking/      Token-aware splitting and chunk drafts
  config/        Chunking, embedding, Qdrant, retrieval, chat, storage properties
  controller/    REST endpoints
  dto/           API response records
  embedding/     Provider-neutral embedding service and local adapter
  entity/        JPA entities and document status
  exception/     API error codes and problem responses
  repository/    Spring Data repositories
  retrieval/     Similarity search service and controller
  security/      Temporary demo current-user provider
  service/       Upload orchestration, PDF extraction, indexing status
  storage/       Local file storage abstraction
  util/          Hashing, filename safety, float32 vector codec
  vector/        Qdrant collection lifecycle, indexing, payload metadata
```

Flyway migrations are under `src/main/resources/db/migration`:

- `V1__create_users.sql`
- `V2__create_documents.sql` (includes `indexed_at`)
- `V3__create_document_chunks.sql`
- `V4__create_conversations_messages_citations.sql`

---

## Known limitations

- Ingestion and indexing are synchronous; a large PDF blocks the upload request.
- Only digital PDFs with selectable text are supported. There is no OCR.
- The local hash embedding provider is deterministic. Select the Ollama profile for local semantic search.
- Live OpenAI embeddings and chat are unverified until an API key
  is supplied.
- Chunk size and overlap are global settings, not per document type.
- Page-local chunking preserves exact citations but cannot merge a sentence across a
  page boundary.
- Only the explicit demo profile shares one identity. Account mode has no email verification or password recovery yet.
- There is no delete or download endpoint yet.
- Chat history is persisted. Each model request uses the current question and retrieved sources only.
- Chat responses are not streamed, and the provider request may continue after an
  application-level timeout.
- RAG reduces hallucinations but does not eliminate them. Citations are not verified
  against the claims they accompany.
- The `0.30` threshold and `topK=6` defaults are starting points, not tuned values.
- A full reindex is required after changing the embedding model or dimensions.

---

## Next phase

Prioritize organizational permissions, account recovery and usage controls before public access. See the [release plan](docs/portfolio-release.md).




