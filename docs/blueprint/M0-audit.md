# M0 · Engineering baseline
17 December 2026 | Local workspace | No application changes

## Decision
Keep the existing upload, authentication, retrieval and persistence boundaries. Begin project ownership work independently. Treat answer quality as an open release issue. The real model smoke check failed. A citation number can be valid while its sentence is unsupported.

## Environment and reproduction
Host Java 22.0.1, project target Java 21, Spring Boot 4.2.0 and Spring AI 2.1.0. Running accounts container uses Temurin 21.0.13.1 on localhost port 8081. Ollama reported llama3.2:3b (a80c4f17acd5) and nomic-embed-text:latest (0a109f422b47). The running image was not rebuilt for this audit. Treat API results as observations of that instance. The Maven suite ran against the workspace.

From repository root in PowerShell with Docker running and local dependencies cached

~~~powershell
docker compose up -d --wait
.\mvnw.cmd -o test
node --check src/main/resources/static/workspace.js
node --check src/main/resources/static/signin.js
node --test documind-web/search.test.mjs
~~~

The first Maven run could not connect to MySQL. The accounts stack has private dependencies and does not supply the test ports. Start the default Compose MySQL 8.4 and Qdrant 1.18.3 services for integration tests. Browser edition tests need the separate documind-web folder.

For a single strict live check use `.\verify-ollama.ps1` against a disposable Ollama-enabled accounts instance. Each run registers a new local synthetic account and stores a PDF and conversation. No cleanup API is available. This audit used three synthetic accounts including diagnostic runs. No real customer data was used.

## One question through the system
Sample `samples/documind-sample.pdf`, SHA-256 `EFC4F0B03D6C21118B8A3308765987E6FF0F0F04E90EF9C891BE708E4798141D`.

1. DocumentService.upload (lines 88–155) validates PDF, extracts pages, chunks and embeds them, flushes document data and initiates vector indexing. A slow embedder directly affects upload response time.
2. DocumentChatController.ask (39–50) calls DocumentChatService.ask with document ID, question and topK. The conversation ID is used during persistence. It does not supply prior turns to this model call.
3. RetrievalService (71–86, 136 onward) scopes similarity search by user and document. RetrievedSourceResolver rechecks database evidence. RagPromptBuilder packs ranked blocks under a soft budget. The first block may exceed it.
4. DocumentChatService (110–130) invokes Spring AI and validates references. AnswerCitationValidator.validate (25 onward) handles abstentions and removes invalid ranks. It cannot tell whether the selected snippet entails a claim.
5. ChatPersistenceService.saveExchange stores the exchange. Read the assistant's cited pages from GET /api/v1/conversations/{id}/messages. Offered pages and cited pages answer different questions.

## Observed failure and controlled repeat
Question — “Where is the extracted page text stored?” Expected MySQL with page 2. Page 2 says “Text is extracted page by page and stored in MySQL.”

The strict smoke assertion failed. A separate diagnostic run returned answered=false and no saved cited page. For the controlled series below, keep one fresh sample document, submit the same question six times without a conversation ID, first topK 3 then 1. Read citations[].pageNumber in response order and filter history citations by cited=true. Durations are model-call milliseconds, excluding retrieval and persistence.

|topK|Offered pages in rank order|Final outcome|Saved cited pages|ms|
|---|---|---|---|---|
|3|3, 2, 1|Abstained|None|794|
|3|3, 2, 1|Abstained|None|509|
|3|3, 2, 1|Abstained|None|495|
|1|3|Abstained|None|236|
|1|3|Unsupported claim about storage in a source object|3|1739|
|1|3|Abstained|None|874|

At K=3 evidence was present at rank two. The API collapses a model abstention and some invalid outputs into the same fallback. The exact cause requires a diagnostic reason code. At K=1 the correct page was absent. Abstention is appropriate when the offered context lacks the answer. One unsupported answer still passed the rank check. These are repeated trials of a single question, not six independent benchmark questions.

## Ordered engineering backlog
|Priority|Change|Exit condition|
|---|---|---|
|1 · answer reliability|Distinguish EMPTY_RETRIEVAL, MODEL_ABSTAIN and INVALID_REFERENCE in internal diagnostics without logging source text. Add the sample as a regression case.|Verify all three branches deterministically. Track correct answer and correct page together in repeated live checks.|
|1 · evidence support|Require an exact supporting excerpt from a selected chunk, validate membership and evaluate meaning separately. Do not equate rank validity with factual support.|Reject the observed unsupported storage claim. Include an answerable and an unanswerable control.|
|2 · ranking|Compare vector-only with lexical and fused retrieval on frozen questions.|Report recall and latency before selecting a configuration.|
|2 · ownership|Add project-scoped access while preserving current owner checks on PDF reads and vector results.|Two-account isolation tests for project, document and evidence reads.|
|3 · capacity|Move long imports to leased jobs and enforce a hard context cap.|Slow provider cannot block project browsing. Oversized first chunk stays within budget.|

## Next module fixtures
[Controller](fixtures/AuthController.java) lines 9 and 12 compose POST /api/v1/auth/register. [Guide A](fixtures/README-v1.md) line 18 should yield a potential mismatch. [Guide B](fixtures/README-v2.md) line 18 should resolve it. These are input files for future tests. No comparator exists yet.

## Interview answer
“Pehle maine retrieval aur generation ko alag measure kiya. Top three mein sahi evidence tha, lekin final answer missing tha. Top one mein evidence miss hua aur ek response galat citation ke saath pass ho gaya. Isliye main retrieval recall, abstention aur claim support ko alag evaluate karunga.”

## Verification summary
- Maven offline retry with healthy dependencies passed 144 tests, zero failures, errors or skips in 81 seconds. Local log at target/m0-retest.log.
- Browser edition passed 8 tests. Both Spring UI scripts passed Node syntax checks.
- Strict live Ollama test failed. No quality gate was relaxed. M0 evidence collection is complete, with live quality still open.
