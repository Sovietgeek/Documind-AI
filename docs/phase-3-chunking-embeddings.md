# Phase 3 — Token-Aware Chunking and Spring AI Embeddings

**Status:** Complete  
**Date:** 2026-12-04  
**Scope:** Transform extracted PDF pages into citation-safe text chunks and generate one
validated embedding vector per chunk.

Qdrant indexing, retrieval, and LLM chat were out of scope for this phase.

> Phase 4 is complete. Qdrant indexing, reindexing, and filtered similarity search are
> documented in [`phase-4-qdrant-retrieval.md`](phase-4-qdrant-retrieval.md).

---

## 1. Why chunking is necessary

A PDF is too large to embed or send to a language model as one unit.

- Embedding models have an input-token limit. Even when a document fits, a single
  vector for a 50-page PDF averages every topic together and loses the detail needed
  to answer a specific question.
- Retrieval works best on focused passages. If a chunk contains five unrelated
  sections, its vector is a blur of all five.
- Citations need a precise source. A chunk that spans pages cannot honestly cite one
  page number.
- Smaller units reduce prompt cost because only the top-ranked passages are sent to
  the LLM.
- Chunking also gives the application a stable unit for storage, re-embedding, and
  future Qdrant point IDs.

The goal is not "the smallest possible chunk". The goal is a passage that is large
enough to contain a complete idea and small enough to retrieve and cite precisely.

---

## 2. What an embedding represents

An embedding model converts text into a fixed-length list of numbers, called a vector.
The vector is a position in a high-dimensional "meaning space". Texts used in similar
ways tend to land near each other.

A deliberately simplified illustration:

```text
"cat"    -> [ 0.82, -0.15,  0.44, ... ]   (1536 numbers)
"kitten" -> [ 0.79, -0.12,  0.41, ... ]   (close to "cat")
"car"    -> [-0.31,  0.67, -0.22, ... ]   (far from "cat")
```

The numbers themselves are not readable labels. What matters is the relationship:
the angle between two vectors is small when their meanings are similar. With
`COSINE` distance, a score near `1` means very similar and a score near `0` means
unrelated.

This is why embeddings can find a passage about "revenue growth" even when the user
asks about "sales increasing" without sharing the exact words.

### Important local-development caveat

The default `local` provider is **not** a trained semantic model. It is deterministic
feature hashing used to exercise batching, persistence, dimension checks, and the
ingestion pipeline without an API key. It does not understand synonyms. Production
retrieval must use a real embedding model such as OpenAI `text-embedding-3-small`.

The application logs a warning at startup whenever the local provider is active.

---

## 3. Chunking strategy

The implementation is `ChunkingService` using Spring AI's `TokenTextSplitter` and
jtokkit's `cl100k_base` tokenizer.

### 3.1 Page-local chunks

Each extracted page is split independently. A chunk never spans two pages.

This gives every chunk an exact **1-based PDF page number**, so a future citation can
say "page 3" without guessing. The chunk index is **0-based and global** across the
document, so ordering is stable.

```text
Page 1 -> chunkIndex 0, pageNumber 1
Page 2 -> chunkIndex 1, pageNumber 2
Page 2 -> chunkIndex 2, pageNumber 2   (if page 2 needed two chunks)
Page 3 -> chunkIndex 3, pageNumber 3
```

Blank pages are skipped. If no page produces usable text, the upload fails with
`422 DOCUMENT_NO_CHUNKS`.

### 3.2 Token-aware sizing

Size and overlap are measured in tokens, not characters. Character counts vary too
much across languages and formatting; token counts are what the embedding model and
LLM actually consume.

| Property | Default | Meaning |
|---|---:|---|
| `documind.chunking.chunk-size-tokens` | `800` | Target maximum tokens per chunk |
| `documind.chunking.overlap-tokens` | `100` | Tokens repeated between adjacent chunks |
| `documind.chunking.min-chunk-size-chars` | `350` | Boundary optimization threshold |
| `documind.chunking.min-chunk-length-to-embed` | `20` | Drop fragments shorter than this |
| `documind.chunking.max-chunks-per-document` | `2000` | Abuse and cost guard |
| `documind.chunking.encoding` | `cl100k_base` | Tokenizer used for counting and splitting |

The splitter first tries to end a chunk near punctuation when there is more text to
process, then falls back to a hard token boundary. The final chunk is never cut at
punctuation just to make it shorter.

### 3.3 Why overlap exists

Without overlap, a sentence split across two chunks can lose its meaning:

```text
Chunk A: ... the contract expires on December
Chunk B: 31, 2027, unless renewed ...
```

With overlap, both chunks contain enough of the boundary to remain understandable.
Overlap is repeated in the next chunk; it does not increase the configured maximum
size of a chunk.

### 3.4 Chunk metadata

Every persisted chunk stores:

- `document_id` and global `chunk_index`
- original 1-based `page_number`
- exact `content` and its character count
- `token_count` measured with the same tokenizer
- SHA-256 `content_hash` for deduplication/debugging
- a stable UUID `qdrant_point_id` for the future vector upsert
- provider, model, dimension, and vector hash in the separate embedding row

The `qdrant_point_id` is generated once when the chunk is created. A retry can reuse it
so Phase 4 overwrites the same Qdrant point instead of creating duplicates.

---

## 4. Chunk size and overlap trade-offs

| Choice | Benefit | Cost |
|---|---|---|
| Very small chunks (100–200 tokens) | Precise retrieval and citations | Fragmented context; more vectors; more storage and retrieval calls; answers may miss surrounding reasoning |
| Very large chunks (1500+ tokens) | More complete context per hit | Diluted embeddings; lower retrieval precision; larger prompts; may exceed model input limits |
| No overlap | Less duplicated text and lower cost | Meaning can be cut at a boundary |
| Large overlap (30%+) | Strong continuity | Duplicate text, redundant vectors, higher embedding cost, near-duplicate retrieval results |

The starting point is **800 tokens with 100 tokens of overlap**:

- It stays well below the 8,191-token input limit of `text-embedding-3-small`.
- 100 tokens is roughly 12% overlap, enough for sentence continuity without excessive
  duplication.
- 800 tokens usually contains several paragraphs, which is a useful retrieval unit.
- The values are configurable because the best size depends on document type. Contracts,
  FAQ pages, and technical manuals should be evaluated separately.

For this MVP, a chunk is also capped by the 2,000-chunk-per-document guard. That keeps
one malicious or unusual upload from creating unbounded embedding cost.

---

## 5. Provider and model selection

### 5.1 Chosen production model

| Setting | Value |
|---|---|
| Spring AI | **2.1.0** BOM |
| Spring Boot | **4.2.0** |
| Provider | OpenAI |
| Model | `text-embedding-3-small` |
| Output dimensions | **1536** |
| Distance metric | **COSINE** |
| Production collection | `documind_chunks_openai_v1` |

`text-embedding-3-small` is a sensible default for a beginner-friendly RAG project:
it is inexpensive relative to larger models, supports 1536 dimensions, and works with
OpenAI's embeddings endpoint through Spring AI's `OpenAIEmbeddingModel`.

Spring AI 2.1.0 is used because it is the release line built for Spring Boot 4.2.x.
Do not mix in Spring AI 1.1.x or 2.0.x dependencies.

### 5.2 Qdrant contract

A Qdrant collection has a fixed vector size. The configuration therefore pins the
vector space together:

```text
provider : model : dimensions
openai:text-embedding-3-small:1536
```

- The production collection is `documind_chunks_openai_v1`.
- The offline collection is `documind_chunks_local_v1`.
- Both use `COSINE`.
- Changing the model or dimensions requires a **new collection name** and a full
  reindex. Never change the vector size of an existing collection in place, and never
  write vectors from two models into one collection.

The application refuses to start if the provider, model, or dimension settings
disagree. It also refuses to reuse the default collection name when a non-default
model or dimension is configured.

### 5.3 Provider modularity

Ingestion depends only on Spring AI's `EmbeddingModel` interface:

```text
DocumentService
      |
      v
EmbeddingService  --->  Spring AI EmbeddingModel
                               |
                 +-------------+-------------+
                 |                           |
        OpenAiEmbeddingModel      LocalHashEmbeddingModel
        (production profile)      (offline dev/test adapter)
```

Changing providers means changing configuration and supplying a compatible
`EmbeddingModel` bean. `DocumentService` and `EmbeddingService` do not import an
OpenAI-specific class.

### 5.4 Enabling OpenAI

Create a local `.env` (never commit it) or set environment variables:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'openai'
$env:OPENAI_API_KEY = 'sk-...'
.\mvnw.cmd spring-boot:run
```

The equivalent environment-variable-only switch is:

```powershell
$env:DOCUMIND_EMBEDDING_PROVIDER = 'openai'
$env:OPENAI_API_KEY = 'sk-...'
```

Without a key, startup fails with a clear message:

```text
documind.embedding.provider=openai requires OPENAI_API_KEY
(or spring.ai.openai.api-key) to be set.
```

Live OpenAI embedding calls have **not** been verified in this environment because no
OpenAI API key is available. The OpenAI configuration and failure path are tested; the
offline pipeline is tested end-to-end.

---

## 6. Dimension validation

Dimension errors are treated as configuration errors, not client errors.

`EmbeddingService` validates every returned vector:

1. The provider returned one vector per input.
2. The vector is not `null`.
3. Its length equals `documind.embedding.dimensions`.
4. Every component is finite (no `NaN` or infinity).
5. The vector is not all zeros.

A mismatch returns `500 EMBEDDING_DIMENSION_MISMATCH` and explains both lengths. A
malformed vector returns `500 EMBEDDING_INVALID_VECTOR`. Provider/network failure
returns `503 EMBEDDING_UNAVAILABLE`.

At startup, `EmbeddingConfigurationValidator` also checks that:

- `documind.embedding.provider` equals `spring.ai.model.embedding`;
- the injected model is the expected local or OpenAI implementation;
- `documind.embedding.model` equals `spring.ai.openai.embedding.model` for OpenAI;
- `documind.embedding.dimensions` equals
  `spring.ai.openai.embedding.dimensions` for OpenAI;
- an OpenAI API key is present;
- the local model's actual dimension matches the configured dimension;
- the local provider uses the fixed model ID `documind-local-hash-v1`, so stored vectors
  are not mislabeled as a different model.

This is deliberate fail-fast behavior. A dimension mismatch discovered after thousands
of vectors have been written would require a full reindex and could silently corrupt
retrieval quality.

---

## 7. Persistence

New migration: `V3__create_document_chunks.sql`.

### `document_chunks`

| Column | Notes |
|---|---|
| `id` | Internal chunk ID |
| `document_id` | FK to `documents`, cascade delete |
| `chunk_index` | 0-based global order within the document |
| `page_number` | 1-based source PDF page |
| `content` | Chunk text (`LONGTEXT`) |
| `token_count` | Tokens in `content` |
| `character_count` | Characters in `content` |
| `content_hash` | SHA-256 of UTF-8 content |
| `qdrant_point_id` | Stable UUID for Phase 4 |
| `created_at`, `updated_at` | UTC timestamps |

Constraints:

- unique `(document_id, chunk_index)`
- unique `qdrant_point_id`
- index `(document_id, page_number)`
- foreign key with `ON DELETE CASCADE`

### `document_chunk_embeddings`

| Column | Notes |
|---|---|
| `id` | Internal embedding ID |
| `chunk_id` | One-to-one FK to `document_chunks`, cascade delete |
| `provider` | For example `openai` or `local` |
| `model` | For example `text-embedding-3-small` |
| `dimensions` | Must match the configured vector size |
| `vector` | Float32 bytes (`MEDIUMBLOB`, 6,144 bytes at 1536 dimensions) |
| `vector_hash` | SHA-256 of the encoded vector |
| `created_at`, `updated_at` | UTC timestamps |

The vector is stored as compact big-endian float32 bytes. This avoids a JSON array
overhead and lets Phase 4 send the same vector to Qdrant without calling the provider
again. Provider, model, and dimension are stored beside the vector so a future reindex
can detect incompatible rows.

A unique constraint on `chunk_id` enforces one embedding per chunk.

> Phase 3 stages vectors in MySQL because Qdrant indexing is the next phase. MySQL
> remains the source of truth for chunks and citations; Qdrant will remain a rebuildable
> index.

---

## 8. Per-vector metadata design

`VectorMetadata` defines the payload that Phase 4 will write with each Qdrant point:

| Field | Purpose |
|---|---|
| `pointId` | Equals `document_chunks.qdrant_point_id`; stable retries |
| `userId` | Tenant filter; never rely on client input |
| `documentId` | Document filter and deletion |
| `chunkId` | Traceability back to MySQL |
| `chunkIndex` | Ordering and adjacency |
| `pageNumber` | Citation page |
| `filename` | Citation display name |
| `content` | Stored by Spring AI as the `doc_content` payload field |
| `contentHash` | Debugging and duplicate detection |
| `tokenCount` | Prompt-budget accounting |
| `embeddingProvider` | Vector-space audit |
| `embeddingModel` | Vector-space audit |
| `embeddingDimensions` | Vector-space audit |
| `embeddingSpace` | Combined provider/model/dimension identity |

The vector itself is not placed in the payload. Qdrant stores it separately.

Phase 4 must apply `userId` and `documentId` filters on every search. Qdrant is not a
security boundary by itself.

---

## 9. Ingestion flow

```text
POST /api/v1/documents
        |
        v
validate PDF (size, type, magic bytes, pages, encryption)
        |
        v
extract page text with PDFBox
        |
        v
chunk each page independently (token windows + overlap)
        |
        v
embed chunks in batches (EmbeddingModel)
        |
        v
validate every vector (count, dimension, finite, non-zero)
        |
        v
store original PDF
        |
        v
persist document + pages + chunks + embeddings in one transaction
        |
        v
status = EMBEDDED, chunk_count = N
```

The upload response is `201 Created`. Ingestion is still synchronous, as in Phase 2,
so the response is returned only after chunking and embedding finish.

No database transaction is held open during PDF parsing or embedding. `DocumentService`
is intentionally not wrapped in a long `@Transactional` method; the final
`saveAndFlush` persists the aggregate in one short transaction.

`indexed_at` remains `NULL`; it will be set only after Qdrant indexing succeeds in
Phase 4.

---

## 10. Chunk inspection API

```http
GET /api/v1/documents/{id}/chunks?page=0&size=20
```

Returns chunk metadata and text, sorted by `chunkIndex`. Vectors and embedding rows are
intentionally not exposed over HTTP.

Example:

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

The endpoint uses the same ownership check as document and page inspection. Page size
is capped at 100.

---

## 11. Failure handling

| Failure | Response | Side effects |
|---|---|---|
| No usable chunks | `422 DOCUMENT_NO_CHUNKS` | No file or rows saved |
| More than 2,000 chunks | `422 DOCUMENT_TOO_MANY_CHUNKS` | No file or rows saved |
| Provider unreachable/error | `503 EMBEDDING_UNAVAILABLE` | No file or rows saved |
| Wrong vector dimension | `500 EMBEDDING_DIMENSION_MISMATCH` | No file or rows saved |
| Null/non-finite/all-zero vector | `500 EMBEDDING_INVALID_VECTOR` | No file or rows saved |
| Database persistence error | Existing error mapping | Best-effort stored-file cleanup |
| Missing OpenAI key with OpenAI selected | Startup failure | No application context |
| Local provider with a non-local model name | Startup failure | No application context; vectors cannot be mislabeled |

Because embedding happens before file storage and persistence, provider failures do not
leave orphan files or partial chunk rows.

---

## 12. Test coverage

Phase 3 adds 33 tests, bringing the suite from 35 to **68 tests**.

| Test class | Tests | Focus |
|---|---:|---|
| `ChunkingServiceTest` | 4 | Page mapping, global indices, token bounds, exact overlap, empty input, chunk cap |
| `ChunkingPropertiesTest` | 4 | Encoding normalization, overlap/size validation |
| `EmbeddingServiceTest` | 6 | Batching, vector encoding/hash, dimension mismatch, invalid vectors, provider failure, vector count |
| `LocalHashEmbeddingModelTest` | 4 | Determinism, dimensions, unit length, fallback vector |
| `EmbeddingPropertiesTest` | 5 | Provider/model/dimension/collection guardrails, distance, defaults |
| `EmbeddingConfigurationValidatorTest` | 6 | Startup consistency checks, missing key, dimension mismatch, mislabeled local model |
| `VectorCodecTest` | 2 | Float32 round trip and malformed input |
| `DocumentControllerTest` | 1 new | Chunk endpoint does not expose vectors |
| `DocumentUploadIntegrationTest` | 1 new | Multi-chunk page, page preservation, persisted embeddings |

The existing Phase 2 tests were updated to expect `EMBEDDED`, `chunkCount`, and the new
chunk endpoint. The integration test uses the real MySQL container and rolls back its
metadata; temporary files are removed afterward.

Actual result:

```text
Tests run: 68, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

### Live verification

The application was started with the default offline provider, and
`samples/documind-phase3-sample.pdf` was uploaded:

```text
id=23, filename=documind-phase3-sample.pdf, size=1600 bytes
status=EMBEDDED, pageCount=3, chunkCount=3, indexedAt=null
```

The chunks endpoint returned three chunks:

| chunk | page | tokens | characters |
|---:|---:|---:|---:|
| 0 | 1 | 37 | 186 |
| 1 | 2 | 47 | 227 |
| 2 | 3 | 50 | 225 |

MySQL contained three `document_chunks` rows and three
`document_chunk_embeddings` rows with:

```text
provider=local
model=documind-local-hash-v1
dimensions=1536
vector_bytes=6144    (1536 * 4)
```

The OpenAI profile was also started without a key to confirm fail-fast behavior:

```text
documind.embedding.provider=openai requires OPENAI_API_KEY
(or spring.ai.openai.api-key) to be set.
```

Live OpenAI embedding generation remains unverified until a key is supplied.

---

## 13. Limitations and next phase

- Vectors are staged in MySQL but not yet written to Qdrant.
- Retrieval, similarity search, and LLM answers are not implemented.
- There is no reindex endpoint yet. The stable chunk IDs and stored vectors make one
  possible without re-parsing the PDF.
- The offline provider is not semantic; it exists for development and tests.
- Chunking is page-local by design. A sentence split across a page boundary is not
  merged; citations stay exact, but a small amount of cross-page context can be lost.
- Chunk size and overlap are global settings. Per-document-type tuning is future work.
- Ingestion is synchronous. A large PDF blocks the upload request until embedding
  finishes; asynchronous ingestion is a later hardening step.

**Phase 4:** create/verify the Qdrant collection with the pinned 1536/COSINE contract,
write chunk vectors with the metadata above, set `INDEXED` and `indexed_at`, and add
idempotent retry/reindex behavior.
