# M1 · Private projects and local AI reliability

## Try it
Open the [local accounts app](http://localhost:8081/), sign in and expand Projects. Create Atlas API, then create Billing. Switch back to Atlas API and rename it. Refresh in the same tab to verify selection. Project names are persisted in MySQL. The selected ID lives in tab storage. A personal PDF stays in the library when switching projects. Attaching sources is a later milestone.

## What changed in the answer pipeline
The Ollama profile now uses extractive answering. Java splits the retrieved, owner-checked context into numbered sentences. Spring AI asks the model to return one sentence ID or 0. Java checks the range and requires overlap with up to two distinct question keywords. It maps the chosen sentence back to the original retrieval rank and returns the excerpt with that rank. Brackets in source text are escaped to avoid false citation markers. Only the rank maps to a persisted page.

For example, sentence 3 may belong to chunk rank 2 on PDF page 7. The response marker is [2] and the user should open page 7. These numbers have separate meanings.

**Trade-off.** This constrains invented wording but cannot prove relevance. A wrong sentence can still share keywords. Short queries, synonyms, Hindi questions about English text and multi-sentence summaries may be rejected. The optional generative profile still has rank-only validation. The original vector ranking is unchanged. The context budget is still estimated before the sentence list is rendered.

## Regression evidence
The isolated local Ollama stack used the same three-page sample as [M0](M0-audit.md). The final six calls used the same PDF and one repeated question, with independent conversation IDs.

|Evidence offered|M0 result|M1 result|M1 model time in ms|
|---|---|---|---|
|Pages 3, 2, 1|Abstained three times|MySQL answer with persisted page 2 each time|373, 126, 105|
|Page 3 alone|One unsupported answer and two abstentions|Three abstentions with zero cited pages|165, 127, 149|

This is a regression check on one question. The warm sample timings do not predict end-to-end latency. One earlier call took over 23 seconds. Do not present these trials as benchmark accuracy.

Reproduce on a disposable accounts instance with §./verify-ollama.ps1 -Port 8081 -Regression§. It creates a synthetic account, document and conversations. The diagnostic series used an isolated stack on port 8093 that was removed afterwards.

## Private project design
- V5 adds projects and jobs. ProjectController exposes list, detail, create and rename for account mode only. ProjectService uses parameterized Spring JDBC queries. Ownership comes from the authenticated session.
- POST /api/v1/projects accepts §{"name":"Atlas"}§. GET /api/v1/projects returns the owner's list. GET /api/v1/projects/{id} returns one project.
- POST /api/v1/projects/{id}/rename accepts §{"name":"Atlas API","generation":0}§. Only an update with matching owner and generation succeeds. The new generation is 1. Another client using 0 receives 409. A different owner receives 404. Write requests require the session CSRF token.
- JobLeaseStore implements a two-minute claim with a unique token per attempt. The database clock controls expiry. A stale worker cannot mark a reclaimed job done. The test exercises duplicate claims sequentially, expiry, reclaim and stale completion. No import worker runs yet. Future workers must also fence writes to their output tables.
- 148 Maven tests and 8 browser-search tests passed. The browser-search suite is for the separate browser edition. Java integration tests cover project isolation, stale rename, CSRF and job claims. The Spring workspace JavaScript was syntax checked.

## Interview rehearsal
**Why change the LLM output contract?** “Model ko answer likhne ki freedom dene par woh galat claim ke saath valid number bhi de sakta tha. Maine local mode mein usse sirf sentence choose karwaya. Java actual quote aur citation banata hai. Relevance ke liye independent evaluation ab bhi chahiye.”

**Why use a generation?** “Do tabs same project edit kar sakte hain. Pehle save par generation badh jaati hai. Dusre tab ka stale write reject hota hai, aur pehla change safe rehta hai.”

**Next gate.** M2 introduces versioned Java and Markdown imports. Keep the fixture pair and verify file and line spans before allowing automatic comparisons.
