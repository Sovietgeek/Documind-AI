# DocuMind AI | Portfolio and release plan

See the [current interview guide](interview.md) for the account-based Ollama edition on port 8081 and the separate browser edition. The private demo instructions below cover the shared offline profile on port 8080.

## Product and demo

For students and analysts reviewing a long PDF, the core job is finding an answer and checking the original page quickly. Keep the first release scoped to one selectable-text PDF per conversation. The strongest interview demo shows where a result came from and what happens when evidence is missing.

1. Open the empty workspace and choose **Try a sample PDF**, or upload a non-sensitive PDF. Show the page and chunk counts.
2. Copy a sentence from Read into Vector search. Open the ranked passage's page and compare the extracted text. The local hash model rewards shared words. It cannot establish semantic relevance.
3. In a separately configured AI environment, ask a question the document answers. Inspect the cited page. Ask an unrelated question and show the fallback. Reopen the conversation after refresh. Each question must be self-contained.
4. Explain the trade-off. MySQL holds canonical text, vectors and citation snapshots. Qdrant provides fast ranking and can be rebuilt from stored vectors in the same embedding space. Retrieved chat hits are checked against the owned MySQL document before prompting. Numeric reference checks cannot establish factual support.

## Private deployment

Use Docker Desktop with Linux containers and JDK 21. The runtime image copies a prebuilt Spring Boot JAR. Run these commands from the project root in PowerShell.

~~~powershell
docker compose up -d --wait
.\mvnw.cmd clean verify
# Continue only after BUILD SUCCESS
.\start-demo.ps1
Invoke-RestMethod http://localhost:8080/api/v1/health
~~~

Open http://localhost:8080/. The first command runs the integration-test dependencies. The last script builds and starts a separate app, MySQL and Qdrant stack. Only the app is published on loopback. The script generates a database password once in ignored .env.demo.local. Keep it with the volumes. Restart with the same script after packaging code changes. Set DEMO_PORT in that file if 8080 is occupied.

~~~powershell
docker compose --env-file .env.demo.local -f compose.demo.yaml ps
docker compose --env-file .env.demo.local -f compose.demo.yaml logs --tail 80 app
docker compose --env-file .env.demo.local -f compose.demo.yaml down
~~~

Stopping preserves named volumes. Keep the MySQL, uploads and vectors snapshots together. A database-only restore leaves the files missing. Use a fresh deployment for a different embedding model. Reindexing existing vectors alone cannot change the embedding space.

**Optional live AI** — use a separate project and port with a fresh ignored .env.ai.local file holding a unique DEMO_DB_PASSWORD, DEMO_PORT=8081, DEMO_PROFILE=openai, DEMO_OPENAI_API_KEY and DEMO_CHAT_MODEL set to a chat model available to the account. Run only with consent to send document text to the provider and incur usage charges. Never put keys in JavaScript or Git.

~~~powershell
docker compose -p documind-ai --env-file .env.ai.local -f compose.demo.yaml up -d --build --wait
~~~

**Private VM option** — build and verify on a runner, then transfer the packaged JAR under target/, Dockerfile, .dockerignore and compose.demo.yaml to a Linux Docker host. Create .env.demo.local on the host with a unique DEMO_DB_PASSWORD. Run the previous compose command with the demo env file and project name documind-demo. Keep loopback binding. Use SSH port forwarding for a supervised interview. Do not publish this shared workspace to anonymous traffic.

## Conversation API

- POST /api/v1/documents/{id}/ask accepts question, optional topK and optional conversationId. Omit the ID for a new thread. A completed exchange returns the conversation and both message IDs. Failed provider calls do not save a completed exchange.
- GET /api/v1/documents/{id}/conversations?page=0 lists the newest activity first.
- GET /api/v1/conversations/{id}/messages?page=0 returns 50 messages at a time in ID order, with citation snapshots and available usage.
- GET /api/v1/capabilities indicates configured chat availability and embedding provider. A configured model still needs a successful live request to establish readiness.

## Public SaaS milestones

| Priority | Work | Acceptance evidence |
|---|---|---|
| P0 · Identity | Individual accounts and logout implemented. Add verified email, recovery, SSO and organization membership. | Two independent accounts cannot read, search, reindex or append to each other's documents. Anonymous writes fail. |
| P0 · Privacy and spend | Upload and model quotas, rate limits, consent, retention policy, deletion across files, vectors, messages and SQL | Demonstrate rejected excess usage, deletion retry and a complete erasure check. Keep document text out of logs. |
| P1 · Reliable ingestion | Private object storage, queued jobs, idempotent retries, progress states and a reconciliation task | Restart a worker mid-upload and recover a single indexed document with matching chunk counts. |
| P1 · AI quality | Evaluate at least 30 labelled answerable and unanswerable questions. Compare topK 3 and 6. Add bounded follow-up context and streaming after the baseline. | Publish recall@k, citation support from manual review, abstention rate, p95 latency and tokens per answer with sample size and model. |
| P1 · Release | Managed MySQL, durable Qdrant, TLS, secrets manager, staged migrations, health probes, alerts and backup restore | Pass CI, run a live-model smoke test, restore a staging backup and rehearse rollback to the previous image before public launch. |

For a public resume link before these milestones, use the isolated browser edition with synthetic data. Keep the live API private. A suitable first hosting target is a single private VM for supervised demos. Estimate cost after choosing a region, traffic level, model and monthly budget.

## Resume wording

- Built a Java 21 and Spring Boot PDF retrieval application with PDFBox, token-aware chunking, MySQL, Qdrant and Spring AI.
- Implemented document-scoped conversation history, citation snapshots and source validation, with Docker Compose packaging and automated integration tests against MySQL and Qdrant.

Only add public deployment, accuracy, throughput or user numbers after measuring them.

## Repeatable offline smoke test

After loading the bundled sample through the empty workspace, run ` .\verify-demo.ps1 ` in PowerShell. It reads the application health, checks MySQL and Qdrant count consistency, and confirms the highest-ranked passage is on page 2. Repeat after redeployment to verify persistence. Use -Port for a custom port.

