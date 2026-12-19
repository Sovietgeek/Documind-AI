# System architecture
Java 21 · Spring Boot · Spring AI 2.1 · modular monolith

One deployable application and a bounded worker pool keep transactions and local debugging simple. Use the existing Spring-served UI with plain HTML, CSS and minimal JS. Parsing, retrieval, evaluation and orchestration stay in Java. Split workers into another process only if queue lag affects interactive requests.

~~~mermaid
flowchart LR
  UI[Web UI] --> S[Spring Security session + CSRF]
  S --> API[Project API]
  API --> DB[(MySQL)]
  DB --> W[Leased job worker]
  W --> P[JavaParser / Markdown / PDFBox]
  P --> F[Versioned evidence]
  F --> DB
  F --> D[Route comparator]
  D --> DB
  F --> L[(Lucene BM25)]
  F --> E[Spring AI EmbeddingModel]
  E --> Q[(Qdrant)]
  API --> A[Answer service]
  A --> L
  A --> Q
  A --> V[Owner + revision check in MySQL]
  V --> G[Spring AI ChatClient]
  G --> C[Citation validator]
  C --> API
~~~

## Module boundaries
- **projects** resolves authenticated user and project access. Controllers bind validated records and return DTOs. Never accept owner ID from the browser.
- **sources** owns import jobs, immutable revisions and evidence. RouteExtractor has a JavaParser adapter. Store fully qualified handler identity including signature. Capture both annotations and their source spans. Markdown rules extract explicit verb and path in a named section.
- **drift** owns operation bindings, comparison results and review transitions. RouteComparator is pure Java, unit tested without Spring. A missing binding returns UNKNOWN. For a supported, confirmed pair compare verb and joined path. Store rule version and inputs.
- **answers** owns SearchPort, fusion, context budget and structured generation. **review** exposes decisions through the drift service. Keep JPA entities internal. Use constructor injection and small feature packages. Avoid generic controllers and a shared utility class.
- **operations** records job duration, queue age, skipped files, model failures, abstentions and retrieval latency with run IDs. No source text, session values or user questions in telemetry.

## Write path and failures
1. Authorize, validate envelope, hash input and commit a revision plus job atomically. Return 202 with job ID. A worker claims a short lease in a transaction. Parsing and model calls run outside the transaction.
2. Persist evidence idempotently. Publish only a complete parse for normal checks. A partial parse requires explicit inspection and cannot close earlier issues. Keep comparison readiness separate from semantic indexing.
3. Pin a manifest of revisions, binding version and rules. Compare in Java. Commit observations and current pointers only if the selection generation still matches. A slow obsolete job cannot replace a newer result.
4. Derived indexes upsert by stable evidence key. Retry transient failures after 5, 30 and 120 seconds, then expose manual retry. Expired leases can be reclaimed. Permanent validation errors return file-specific reasons. Rebuild indexes from MySQL.
5. A review transaction checks the expected version, appends an event and advances the state. Never automatically edit a repository.

## GenAI path
Use Ollama locally through Spring AI. Start with nomic-embed-text and llama3.2:3b. Pin actual model digests during evaluation. Keep incompatible embeddings in separate collections. Prefix document and query inputs consistently with the selected model. Preserve page boundaries and Java method boundaries while splitting long content.

Filter both retrievers by authorized project and selected revisions. Fetch top 20 from each. Fuse by evidence ID using sum of 1/(60 + rank) over lists containing the item, ranks starting at 1. BM25 helps exact identifiers and vectors help paraphrases. Compare with each alone before keeping the added complexity. Deduplicate overlapping passages and take up to five within the measured context budget.

Rehydrate evidence from MySQL, verify ownership and pinned revision again, then send labelled excerpts to the local model. Request JSON claims with evidence IDs. Reject invalid IDs, missing references and malformed output. Compute page and line links server-side. Valid IDs alone cannot establish entailment, so evaluate support manually and show the excerpt. Use a calibrated evidence threshold on development examples. Below threshold, return insufficient evidence. On conflict show both sides. On model failure return excerpts labelled search results only. If Qdrant fails, label lexical-only mode.

## Proposed HTTP contracts
Under /api/v1, use existing session authentication and CSRF for writes. P means /projects/{projectId}. All nested IDs are checked against P.

|Method and route|Input|Success|
|---|---|---|
|POST /projects|name|201 id, generation|
|POST P/imports|multipart snapshot, release label, source key|202 jobId, revisionId or 200 duplicate|
|GET P/jobs/{id}|none|200 state, counts, skipped files|
|POST P/bindings|claim key, handler signature, revision IDs|201 bindingId, version|
|POST P/checks|revision IDs, binding IDs, expected generation|202 runId|
|GET P/findings|status, cursor, limit up to 50|200 items, nextCursor|
|GET P/findings/{id}|none|200 observations, evidence, history|
|POST P/findings/{id}/reviews|decision, reason, expectedVersion|201 state, version|
|POST P/questions|question, revision IDs|200 outcome, claims, citations, mode|
|DELETE P|expected generation|202 cleanup job|

Use 401 for missing session, 403 for CSRF, 404 for inaccessible IDs, 409 for version conflicts, 413 for size limits and 422 for invalid manifests. Return a stable error code, safe detail and trace ID. Preserve existing document APIs.
