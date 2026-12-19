# Phase 4 - Qdrant Indexing and Retrieval

**Status:** Complete  
**Date:** 2026-12-04  
**Scope:** Store the vectors staged in MySQL in Qdrant, keep indexing idempotent,
and retrieve ranked chunks with tenant/document filters.

LLM answer generation is intentionally **not** part of this phase. Phase 4 returns
retrieved chunks and citations only.

---

## 1. What this phase adds

Before Phase 4, the ingestion pipeline ended in MySQL with status `EMBEDDED` and a
stored float32 vector for every chunk. Phase 4 adds:

1. A pinned Qdrant service in Docker.
2. A validated Qdrant collection with the correct vector size and `COSINE` distance.
3. Payload indexes for filtered fields.
4. Idempotent batch upsert using the stable `document_chunks.qdrant_point_id`.
5. `INDEXED` status and a non-null `indexed_at` after a successful write.
6. A reindex endpoint that rebuilds Qdrant points from MySQL without re-embedding.
7. An index-status endpoint that compares the MySQL chunk count with the Qdrant point
   count.
8. A similarity-search endpoint with mandatory `userId` filtering and optional
   `documentId` filtering.
9. Collection, indexing, retrieval, failure-mapping, and end-to-end tests.

The ingestion path is now:

```text
PDF upload -> validation -> page extraction -> token-aware chunking
           -> embeddings -> MySQL persistence -> Qdrant upsert -> INDEXED
```

Retrieval is:

```text
question -> query embedding -> Qdrant search (userId + optional documentId)
         -> ranked chunks with filename, page, score, and distance
```

---

## 2. Qdrant service

`compose.yaml` pins the server to `qdrant/qdrant:v1.18.3`, the same minor version as
the Qdrant Java client (`1.18.0`) used by Spring AI 2.1.0. A server two or more minor
versions ahead triggers a client/server compatibility warning.

| Item | Value |
|---|---|
| Container | `documind-qdrant` |
| HTTP API / dashboard | `http://localhost:6333` |
| gRPC API used by Spring AI | `localhost:6334` |
| Volume | `documind-qdrant-data` |
| Image | `qdrant/qdrant:v1.18.3` |

Start both services:

```powershell
docker compose up -d
docker compose ps
```

The Qdrant health check opens a TCP connection to port 6333. The container has bash
but not curl or wget.

> The Qdrant volume is a derived index, not the source of truth. If the volume is
> lost, MySQL still has every chunk and vector, and `POST /documents/{id}/reindex`
> rebuilds the points.

---

## 3. Collection contract

A Qdrant collection has a fixed vector size and distance. The collection name,
dimension, and distance are part of the embedding-space contract.

| Setting | Local default | Production |
|---|---|---|
| Provider | `local` | `openai` |
| Model | `documind-local-hash-v1` | `text-embedding-3-small` |
| Dimensions | `1536` | `1536` |
| Distance | `COSINE` | `COSINE` |
| Collection | `documind_chunks_local_v1` | `documind_chunks_openai_v1` |
| Content field | `doc_content` | `doc_content` |

At startup, `QdrantCollectionManager`:

- creates the collection if it is missing and initialization is enabled;
- validates an existing collection instead of silently reusing it;
- rejects a different vector size;
- rejects a non-`COSINE` distance;
- rejects named vectors;
- creates missing payload indexes for `userId`, `documentId`, and `embeddingSpace`.

If the collection is incompatible, startup fails with an actionable message. A
collection cannot be resized in place: use a new collection name and reindex.

---

## 4. Payload and point identity

Each point ID is the UUID already stored in `document_chunks.qdrant_point_id`. Retries
therefore overwrite the same point instead of creating duplicates.

| Payload field | Example | Purpose |
|---|---|---|
| `doc_content` | `"Either party may..."` | Chunk text returned to retrieval and future prompts |
| `userId` | `"1"` | Mandatory tenant filter |
| `documentId` | `"23"` | Document filter and deletion |
| `chunkId` | `"62"` | Traceability back to MySQL |
| `chunkIndex` | `1` | Ordering within the document |
| `pageNumber` | `2` | 1-based citation page |
| `filename` | `"contract.pdf"` | Citation display name |
| `contentHash` | SHA-256 | Integrity/debugging |
| `tokenCount` | `47` | Prompt-budget planning |
| `embeddingProvider` | `"local"` | Vector-space audit |
| `embeddingModel` | `"documind-local-hash-v1"` | Vector-space audit |
| `embeddingDimensions` | `1536` | Vector-space audit |
| `embeddingSpace` | `"local:documind-local-hash-v1:1536"` | One-field vector-space identity |

### Why the IDs are strings

Spring AI 2.1's Qdrant value converter writes Java `Long` values as strings. If the
payload contains strings but the filter uses an integer match, Qdrant finds nothing.
DocuMind avoids that class of bug by storing `userId`, `documentId`, and `chunkId`
explicitly as strings and using **keyword** payload indexes and keyword filters. The
API converts them back to `Long` in responses.

---

## 5. Indexing flow

`VectorIndexingService` builds a plan from the chunks and vectors already stored in
MySQL. It never calls the embedding provider during indexing.

```text
load document + chunks + embeddings
        |
        v
validate embedding space (provider, model, dimensions)
        |
        v
delete old points for (userId, documentId)
        |
        v
upsert precomputed vectors in batches (default 64)
        |
        v
mark document INDEXED and set indexed_at
```

### Idempotency

- The delete step removes any stale points for the same document and owner.
- Upsert uses the stable chunk UUID as the Qdrant point ID.
- Reindexing the same document repeatedly leaves exactly one point per chunk.
- MySQL duplicate uploads are still rejected by `(owner_id, sha256)`.

### Failure handling

If Qdrant is unavailable or rejects a write:

1. The partial points for the document are deleted best-effort.
2. The document is marked `FAILED` with a safe error message.
3. MySQL chunks and vectors remain intact.
4. The API returns `503 VECTOR_STORE_UNAVAILABLE` for transport failures or
   `500 VECTOR_INDEXING_FAILED` for other write failures.
5. After the cause is fixed, `POST /api/v1/documents/{id}/reindex` retries the write.

A failed upload still leaves the document and its vectors recoverable. Qdrant is never
the source of truth.

### Status lifecycle

```text
UPLOADED -> PROCESSING -> EXTRACTED -> EMBEDDED -> INDEXED
                                             \-> FAILED -> reindex -> INDEXED
```

`indexed_at` is set only after every batch succeeds.

---

## 6. Retrieval flow

`RetrievalService` performs these steps:

1. Normalize and validate the query (non-blank, bounded length).
2. Resolve `topK` (default 6, maximum 20).
3. Read the current user from `CurrentUserProvider`; the user ID is never accepted
   from a request parameter.
4. If `documentId` is present, verify that the document belongs to the current user
   and is `INDEXED`.
5. Embed the query with the same `EmbeddingModel` used during ingestion.
6. Search Qdrant with:
   - a mandatory `userId` filter;
   - an optional `documentId` filter;
   - `topK`;
   - the configured cosine-similarity threshold.
7. Map each hit to a ranked response with citation metadata.

The embedding is computed explicitly with `EmbeddingService.embedQuery(...)`, then
passed to `VectorStore.similaritySearch(float[], SearchRequest)`. This validates the
query vector once and prevents Spring AI from embedding the query a second time.

### Defaults

| Setting | Default | Meaning |
|---|---:|---|
| `documind.retrieval.top-k` | `6` | Results returned when the request omits `topK` |
| `documind.retrieval.max-top-k` | `20` | Hard request limit |
| `documind.retrieval.similarity-threshold` | `0.30` | Minimum cosine similarity |
| `documind.retrieval.max-query-length` | `2000` | Maximum query characters |

`SearchRequest.similarityThreshold` must be in `[0, 1]`. Qdrant applies it as a score
threshold. A value of `0.0` still excludes negative cosine scores.

---

## 7. Cosine similarity and relevance scores

An embedding is a vector, and cosine similarity measures the angle between two
vectors. It ignores vector length and asks: do these vectors point in a similar
direction?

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

DocuMind returns both values:

- `score` is Qdrant's cosine similarity. **Higher is better.**
- `distance` is `1 - score`. **Lower is better.**

The score is a ranking signal, not a calibrated probability. A `0.61` does not mean
"61% correct". Tune the threshold against real documents and questions.

The local hash provider is deterministic feature hashing, not a semantic model. It
matches shared words but does not understand synonyms. Production retrieval must use
OpenAI `text-embedding-3-small` or another real embedding model.

---

## 8. API

Base path: `/api/v1`

| Method | Path | Purpose | Success |
|---|---|---|---|
| `POST` | `/documents` | Upload, extract, chunk, embed, and index a PDF | `201 Created` |
| `GET` | `/documents?page=0&size=20` | List documents | `200` |
| `GET` | `/documents/{id}` | Document metadata and status | `200` |
| `GET` | `/documents/{id}/pages` | Page-numbered extracted text | `200` |
| `GET` | `/documents/{id}/chunks` | Chunk text and metadata | `200` |
| `POST` | `/documents/{id}/reindex` | Rebuild Qdrant points from MySQL | `200` |
| `GET` | `/documents/{id}/index-status` | Compare MySQL chunks with Qdrant points | `200` |
| `GET` | `/documents/{id}/search?query=...&topK=...` | Search one owned document | `200` |
| `GET` | `/search?query=...&documentId=...&topK=...` | Search all owned documents | `200` |

### Search example

```powershell
$q = [uri]::EscapeDataString('embedding maps text to a numeric vector')
Invoke-RestMethod "http://localhost:8080/api/v1/search?query=$q&topK=3" |
  ConvertTo-Json -Depth 6
```

Response shape:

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

### Error behavior

| Situation | Response |
|---|---|
| Blank/oversized query | `400 INVALID_SEARCH_QUERY` |
| `topK` outside `1..20` | `400 INVALID_TOP_K` |
| Missing required query parameter | `400 INVALID_REQUEST` |
| Document does not exist or belongs to another user | `404 DOCUMENT_NOT_FOUND` |
| Document filter points to a non-indexed document | `409 DOCUMENT_NOT_INDEXED` |
| Qdrant unreachable | `503 VECTOR_STORE_UNAVAILABLE` |
| Qdrant rejects a search | `500 VECTOR_SEARCH_FAILED` |
| Qdrant rejects an indexing write | `500 VECTOR_INDEXING_FAILED` |

---

## 9. Tests

Phase 4 adds:

| Test class | Tests | Type |
|---|---:|---|
| `QdrantCollectionManagerTest` | 8 | Unit |
| `QdrantPropertiesTest` | 3 | Unit |
| `RetrievalPropertiesTest` | 4 | Unit |
| `VectorIndexingServiceTest` | 9 | Unit |
| `RetrievalServiceTest` | 8 | Unit |
| `DocumentUploadIntegrationTest` | 14 | Full context: MVC + MySQL + Qdrant + PDFBox |

The integration class uses a dedicated `documind_chunks_test_v1` collection and
deletes the current user's points after every test. MySQL rows are rolled back by the
test transaction, but Qdrant writes are external and are cleaned up explicitly.

Covered behavior includes:

- collection creation with size 1536 and `COSINE`;
- rejection of wrong dimension, wrong distance, and named vectors;
- payload-index creation;
- precomputed-vector upsert without re-embedding;
- delete-before-upsert ordering and batching;
- idempotent repeated reindex and stable point count;
- `INDEXED` plus `indexed_at` after upload;
- failed indexing marks the document `FAILED` and removes partial points;
- transport failures map to `503`;
- `userId` is always applied; `documentId` is optional;
- another user's identical vector is never returned;
- search rejects non-indexed documents;
- score and distance mapping;
- invalid query/`topK`/document-filter responses.

Full suite: **106 tests, 0 failures**.

---

## 10. Live verification

Environment: local MySQL 8.4 on port 3308, Qdrant 1.18.3 on ports 6333/6334,
offline local embedding provider.

Existing document `23` (`documind-phase3-sample.pdf`, 3 pages, 3 chunks) was
reindexed from its stored vectors:

```text
POST /api/v1/documents/23/reindex -> 200 OK
status=INDEXED
indexedAt=2026-12-04T18:11:16.619079Z
```

```text
GET /api/v1/documents/23/index-status
expectedChunkCount=3
pointCount=3
consistent=true
collection=documind_chunks_local_v1
```

Two additional reindex calls left `pointCount=3`, confirming idempotency.

Search:

```text
GET /api/v1/search?query=embedding maps text to a numeric vector similar meaning&topK=3
```

Returned one result:

| Field | Value |
|---|---|
| Rank | 1 |
| Document | 23 |
| Chunk | 62 |
| Page | 2 |
| Score | 0.609994 |
| Distance | 0.390006 |
| Filename | documind-phase3-sample.pdf |

An unrelated query (`quantum banana telescope`) returned `resultCount=0` because no
chunk passed the `0.30` threshold. Searching document `4` (status `EXTRACTED`, no
chunks) returned `409 DOCUMENT_NOT_INDEXED`.

Qdrant collection inspection confirmed:

```text
size=1536, distance=Cosine
payload indexes: userId=keyword, documentId=keyword, embeddingSpace=keyword
```

The live OpenAI semantic path remains unverified because no `OPENAI_API_KEY` is
available in this environment.

---

## 11. Key files

| Area | Files |
|---|---|
| Configuration | `QdrantProperties`, `RetrievalProperties`, `QdrantConfiguration` |
| Collection lifecycle | `QdrantCollectionManager` |
| Indexing | `VectorIndexingService`, `DocumentIndexingSourceLoader`, `VectorMetadata` |
| Retrieval | `RetrievalService`, `RetrievalController` |
| DTOs | `RetrievalResponse`, `RetrievedChunkResponse`, `DocumentIndexStatusResponse` |
| Service integration | `DocumentService`, `DocumentRepository` |
| Failures | `VectorStoreFailures`, vector/search exception classes |
| API errors | `GlobalExceptionHandler`, `ApiErrorCode` |
| Tests | `QdrantCollectionManagerTest`, `VectorIndexingServiceTest`, `RetrievalServiceTest`, `DocumentUploadIntegrationTest` |
| Configuration files | `application.properties`, `application-openai.properties`, `compose.yaml` |
| Migrations | `V2__create_documents.sql` already defines `indexed_at`; no Phase 4 schema change was required |

---

## 12. Known limitations

- No LLM answer generation or conversation history yet; Phase 4 returns chunks only.
- No authentication yet; every request uses the local demo user.
- The local hash provider is deterministic but not semantic.
- Live OpenAI embeddings and semantic retrieval are unverified without an API key.
- Ingestion and indexing are synchronous; a large PDF blocks the upload request.
- No delete endpoint yet. The Qdrant delete-by-`documentId` path is ready for it.
- The `0.30` threshold and `topK=6` defaults are starting points, not tuned values.
- Qdrant is a derived index. A full reindex is required after a vector-space change.

---

## 13. Next phase

Phase 5 adds synchronous RAG chat:

1. Conversation and message tables.
2. Conversation-scoped document selection with ownership checks.
3. Retrieval through the existing `RetrievalService`.
4. A bounded prompt builder with numbered context and citation instructions.
5. Spring AI `ChatClient` answer generation.
6. A no-answer fallback when retrieval is empty or weak.
7. Token accounting, persisted citations, and end-to-end tests.
