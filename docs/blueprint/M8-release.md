# DocuMind | Release review and interview walkthrough

**Decision** Ready for a portfolio demonstration. The [public demo](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/review.html) runs a scripted example in the browser. Use the [local accounts application](../../README.md#run-locally) to demonstrate real imports and model calls. Public backend deployment remains open.

## A 90-second demo

1. **0–20 seconds.** A developer copies `POST /api/users/register` from the guide. Spring declares `POST /api/v1/auth/register`. Show the source lines. Ask whether a client reaches Spring directly.
2. **20–45 seconds.** Confirm the difference for the direct client. Move to Atlas v2. The guide now agrees and the review closes. Show the preserved history. In the Java app a reviewer first pairs the heading with a handler.
3. **45–65 seconds.** Move to v3. A gateway maps the external path to Spring. Dismiss with the reason. Coverage stays at 0 of 1 because the two strings still differ. A valid deployment exception and an exact match answer different questions.
4. **65–90 seconds.** Open the [evaluation](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/evaluation.html). Explain one missed answer. The expected page for the vector metadata question was retrieved, yet the answer stage declined. Inspect ranked excerpts and selection separately before changing retrieval.

## Interview questions

**Why would a team use this alongside a general chat assistant?**

A team can save the same operation across revisions, see who owns the evidence and review an earlier decision when the source changes. A chat explanation alone leaves someone to repeat that comparison on every release.

**Which decisions need a model?**

JavaParser extracts mappings and Java compares HTTP methods and paths. A model can explain the difference or propose wording. For project questions, Spring AI connects to the model for evidence selection. The application checks excerpts and attaches stored locations. A matching quote can still be irrelevant, so source containment alone cannot establish correctness.

**Why hybrid retrieval?**

BM25 helps with exact identifiers. Cosine similarity can find related wording. Reciprocal rank fusion adds contributions based on rank so scores on different scales can be combined. For ten synthetic conflict questions, each retriever averaged 95% Recall@5 and fusion reached 100%. These ten examples cannot predict performance on unseen repositories.

**What would you improve next?**

The M8.3 run flagged all ten conflicts and nine additional prompts. Inspect the nine cases, label a separate validation set and compare warning precision at fixed conflict recall. Project search scores up to 160 passages in memory. Measure latency and recall on larger projects before moving it to an indexed service. Qdrant currently supports single-PDF search.

## Release evidence

Reviewed application commit [70526a9](https://github.com/Sovietgeek/Documind-AI/commit/70526a94895adcf3c1ec23f5e975019f3600038c). Local Maven verify ran 201 tests with 200 passes, zero failures or errors and one optional live GitHub test skipped in the default suite.

The separate live import attempt returned HTTP 502 (`GITHUB_UNAVAILABLE`). GitHub DNS resolution also failed on the test host. Use the [Atlas ZIP fixtures](../../README.md#follow-one-change) for an offline demonstration. Recheck the live path before relying on a network import in an interview.

| Check | Evidence and scope |
|---|---|
| Access boundaries | [AccountIntegrationTest](../../src/test/java/com/documind/AccountIntegrationTest.java) covers session and CSRF requirements, cross-owner project, PDF, revision and quality access, and removal. |
| Local upload | [SnapshotReader](../../src/main/java/com/documind/sources/SnapshotReader.java) limits upload to 10 MiB, ZIP to 500 entries and 40 MiB expanded, individual sources to 1 MiB and route count to 2,000. [Tests](../../src/test/java/com/documind/sources/SnapshotReaderTest.java) exercise unsafe paths, duplicates, oversized files and excess routes. |
| GitHub | [GitHubSnapshot](../../src/main/java/com/documind/sources/GitHubSnapshot.java) checks 10 MiB compressed, 5,000 archive entries, 500 selected files, 1 MiB each and 10 MiB selected content. These are implementation limits, not throughput measurements. |
| Deployment | [VM checks](../../checks/vm.cjs) and [preflight](../../checks/preflight.ps1) passed. The local accounts app binds to loopback on 8081. MySQL and Qdrant have no host port on this stack. Staging configuration was validated locally. No cloud availability or load test was performed. |

## Recheck locally

Use the developer stack for tests and the separate accounts stack for preflight. Run from PowerShell with Docker running.

~~~powershell
docker compose up -d --wait
./mvnw.cmd verify
./mvnw.cmd "-Dgithub.live=true" "-Dtest=AccountIntegrationTest#importsPublicDefaultBranchIntoPrivateProject" test
node checks/vm.cjs
./start-accounts.ps1
./checks/preflight.ps1
~~~

## Resume wording

- Built a Java and Spring Boot review workflow that compares Spring MVC handlers with Markdown routes and tracks decisions across repository revisions.
- Combined BM25 and vector search with reciprocal rank fusion and validated source excerpts for Spring AI answers.
- Evaluated 40 synthetic prompts in [M8.3](M8-evaluation.md). Seven of ten answerable prompts matched the reference exactly and all ten missing-evidence prompts were declined. These results describe separate subsets of a saved run.
