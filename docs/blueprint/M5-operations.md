# M5 · Local operations and reliability
19 December 2026 · Private accounts app

## Walkthrough

Open the [engineering desk](http://localhost:8081/). The counters summarize the signed-in owner's projects, PDFs, saved answers and outstanding work. Refresh activity to fetch new counts. The cleanup notice polls while work is pending. No public monitoring endpoint lists source names or user activity.

1. Create a disposable project and upload [Atlas v1](Atlas-v1.zip) in Source explorer. The browser sends multipart data to POST /api/v1/projects/{id}/imports/jobs. The server returns 202. Navigate to another panel while processing or reload. GET on the same path returns the latest job for that project.
2. Try a ZIP with an unsupported file in a disposable test project. Invalid snapshots produce a visible failure. Correct the file and submit again. File-level parse failures appear in the existing skipped-file report. Re-importing identical accepted content reuses its revision.
3. In Ask this project, choose a snapshot and PDFs. Open the evidence behind an answer. The second pass ranks sentences only when the first selection yields no accepted claims. It does not change original BM25 or vector ranks.
4. Delete only test data. The dialog names the item, explains the consequences and focuses Cancel. Deleting a project removes its snapshots, drift checks, decisions, jobs and project answers together. Personal library PDFs stay available. Removing a PDF removes its chats and every saved project answer that included it, even if that answer also used other sources.

## Design decisions

~~~mermaid
flowchart LR
  A[Session and CSRF] --> B[Validate upload envelope]
  B --> C[(MySQL queue)]
  C --> D[Two minute lease]
  D --> E[Parse in memory]
  E --> F[Lock project and verify token]
  F --> G[Save revision and drift checks]
  G --> H[Commit with completed job]
  D --> I[Backoff or terminal failure]
  J[Remove PDF] --> K[Commit relational removal and cleanup task]
  K --> L[Remove stored bytes and Qdrant points]
  L --> M[Remove cleanup task on success]
~~~

- **Durability.** Input bytes are temporarily stored as Base64 in a JSON payload. A terminal status clears the payload. At most one queued or running snapshot is accepted per project. The worker claims a row with an atomic conditional update and parses outside the write transaction. A stale lease cannot commit results. The row lock and unique digest keep imports idempotent. The original synchronous endpoint remains available for older API clients. PDF ingestion still runs synchronously.
- **Retry.** Transient import failures wait 5, 30 and 120 seconds. A fourth caught failure is terminal. Invalid requests fail immediately. An expired lease can be reclaimed. There is no heartbeat, so consistently slow parses that exceed two minutes may need a smaller snapshot. This is a bounded local design for trusted inputs.
- **Deletion.** The PDF row and cleanup task change in one MySQL transaction. Global search checks the relational owner while external deletion is pending. File and vector cleanup are idempotent. A failed cleanup backs off to at most ten minutes between retries. Retry count is visible to the owner. A long-running answer must recheck database rows before saving to avoid resurrecting removed excerpts. Backups and previously exported copies are outside this lifecycle.
- **Limits.** The local account mode uses a per-process fixed-minute counter for expensive search, model, upload, import and reindex calls. It allows 90 requests per account per minute, with a separate 20 registrations per remote address per minute. A rejected request receives 429 and Retry-After. This is not a distributed quota or login lockout. The demo profile remains a local shared identity.
- **Answer selection.** Candidate sentences are ranked by shared query terms divided by the square root of 8 plus distinct sentence terms. The source reference travels with the sentence. Heading lines and opening braces are filtered. If the first pass abstains, only a compact candidate with every query term is eligible for a second model call. The model must extract a literal answer phrase. Java rejects invented spans, repetition of the query and missing numeric values for some quantitative questions. It returns the full source sentence when the span passes. Otherwise the UI labels the quote RELATED_EXCERPT and excludes it from answer counts. The same model performs both passes, so agreement is not independent verification. Sentence overlap is a heuristic. It cannot verify a claim or guarantee semantic equivalence.

## Implementation map

|Area|Starting file|
|---|---|
|Job intake, claim, processing and backoff|src/main/java/com/documind/sources/ImportQueue.java|
|Transactional deletion|src/main/java/com/documind/operations/RemovalService.java|
|Physical cleanup and retries|src/main/java/com/documind/operations/PdfCleanup.java|
|Account metrics and limits|OperationsController.java and ApiBudget.java under operations|
|Sentence ranking|src/main/java/com/documind/knowledge/SentenceRanker.java|
|Workspace UI|src/main/resources/static/dashboard.css, operations.js and sources.js|
|Migration|src/main/resources/db/migration/V9__durable_operations.sql|

## Interview rehearsal

**Why a database queue?** “Snapshot aur job status ek hi database mein hain. Worker crash ho toh remaining job dobara claim ho sakta hai. Final transaction mein lease token verify karta hoon, taaki purana worker duplicate result publish na kare.”

**Why keep a cleanup task?** “MySQL, disk aur Qdrant ko ek local transaction mein commit nahi kar sakte. Isliye PDF access aur history pehle database se remove karta hoon. Pending cleanup record worker ko batata hai ki external copies abhi delete karni hain.”

**What remains before scale?** Measure queue age, CPU, storage growth and model capacity. Move expensive jobs to dedicated workers if interactive latency grows. Use shared quotas and an ingress policy for a multi-instance deployment. Add lease renewal and test crash recovery under load before accepting untrusted public snapshots.

## Local verification · 19 December 2026

[Dashboard screenshot](M5-dashboard.png) · [Final retrieval report](M5-evaluation.md) · [Fresh delivery guide results](M5-transfer.json) · [Release rehearsal](M5-release.md)

|Experiment on the same 10 answerable prompts|Direct responses|Interpretation|
|---|---:|---|
|[M4 baseline](M4-evaluation.md)|6|Four missed despite correct retrieval|
|[Reorder the full context](M5-first.md)|0|Rejected after the real model regressed|
|[Original ordering plus yes/no check](M5-second.md)|5|Rejected because two useful quotes were still declined|
|[Original ordering plus literal answer span](M5-evaluation.md)|8|All eight contained the expected evidence. Two questions still received no answer|

The missing answers concern the endpoint for inspecting token counts and the recommended production model. All ten missing-information prompts and ten ambiguous prompts were declined. The ten conflict checks all displayed a paired difference, with direct extracted claims for five. The repeated suite was used for tuning. Do not report these numbers as general accuracy. One fresh synthetic delivery guide gave four expected answers and four correct refusals. The transfer test checks expected substrings and abstentions, not general semantic fidelity.

- Maven package ran 171 tests with zero failures, errors or skips. The separate browser search suite passed eight tests. The cleanup retry test used a simulated vector failure and a real MySQL transaction.
- Chromium verified background snapshot import, review and draft, two PDFs, saved citations, cancellation, PDF deletion, cleanup and project deletion with the remaining independent PDF still present. Tests used synthetic accounts. The separate source explorer script checked rechecks, history and horizontal overflow at 360 px.
- After warm-up, 40 project requests measured p50 543 ms and p95 870 ms. The operations endpoint took p50 12.6 ms and p95 17.8 ms for 100 sequential localhost reads with one project and two documents. Neither test demonstrates concurrent capacity or a hosted SLA.
- Local health and guest access checks passed. The staging overlay was validated as configuration only. Actual provider outages, backups, restore, distributed quotas, external TLS and a hosted Java release remain unverified.
