# DocuMind AI

[![Verify DocuMind](https://github.com/Sovietgeek/Documind-AI/actions/workflows/verify.yml/badge.svg)](https://github.com/Sovietgeek/Documind-AI/actions/workflows/verify.yml)

**Which API can a new developer trust when the guide and the code disagree?** DocuMind pairs Markdown instructions with Spring MVC handlers, tracks changes across releases and lets engineers inspect the evidence behind a proposed correction.

[Try the public walkthrough](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/review.html) · [Browser PDF search](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/) · [Measured results](docs/blueprint/M5-evaluation.md) · [Run locally](#run-locally)

The public walkthrough uses fictional snapshots and runs entirely in the browser. This repository contains the Java application. Run it locally for authenticated projects, JavaParser, background processing and Spring AI inference.

![Accounts dashboard with project, library, answer and job counters](docs/blueprint/M5-dashboard.png)

## Follow one change

|Release|Evidence|Review|
|---|---|---|
|[Atlas v1](docs/blueprint/Atlas-v1.zip)|README says `POST /api/users/register`. The controller declares `POST /api/v1/auth/register`.|Pair the operation and confirm the difference after checking the deployment.|
|[Atlas v2](docs/blueprint/Atlas-v2.zip)|The guide now agrees with Spring.|The next import closes the finding and keeps the earlier decision.|
|[Atlas v3](docs/blueprint/Atlas-v3.zip)|The old path returns with a documented gateway alias.|Review reopens. The owner can dismiss the finding with a reason.|

The first pairing is explicit. Exact method and path checks run in Java. Unsupported mappings and incomplete snapshots remain unresolved. The model can explain a difference and suggest wording. It cannot change the repository.

## Architecture

~~~mermaid
flowchart LR
  UI[Browser] --> API[Spring Boot + Security]
  API --> Q[MySQL jobs and leases]
  Q --> AST[JavaParser and Markdown]
  AST --> D[Route comparison]
  D --> DB[(MySQL evidence and reviews)]
  API --> PDF[PDFBox and chunking]
  PDF --> DB
  PDF --> V[(Qdrant single-PDF search)]
  DB --> H[Project BM25 + cosine + RRF]
  H --> AI[Spring AI and Ollama]
  AI --> C[Evidence selection and citation checks]
  C --> UI
~~~

|Concern|Engineering choice|
|---|---|
|Versioning|Sorted file manifests and SHA-256 deduplicate imports. A lease token guards the final transaction.|
|Evidence|Project retrieval uses exact cosine and BM25 over up to 160 passages. Reciprocal rank fusion combines positions. Citations come from stored page and line locations.|
|Isolation|Session-based access, CSRF checks, project ownership, private PDF selection and per-instance request budgets.|
|Recovery|An import can retry after a worker failure. Removing a PDF revokes database access and queues file and vector cleanup.|

## Run locally

Requires JDK 21, Docker Compose, PowerShell 7, Node for browser tests and Ollama on the host. Run these commands from the repository root. The first run downloads models and container images.

~~~powershell
ollama pull nomic-embed-text
ollama pull llama3.2:3b
docker compose up -d --wait
.\mvnw.cmd verify
node --test checks/browser/search.test.mjs
docker compose stop mysql qdrant
.\start-accounts.ps1
.\checks\preflight.ps1
~~~

Open [localhost:8081](http://localhost:8081/) and create a local account. Create a project, import Atlas v1, then select the guide and handler in Source explorer. Use **Save pair & check**. Upload the two [example PDFs](samples) and open **Ask this project**. Try “Where is the extracted page text stored?” and inspect the cited page. No paid model key is needed.

## Evidence and limits

The local suite includes 171 Java tests and eight browser retrieval tests. On a repeated synthetic diagnostic the final selector answered 8 of 10 answerable questions and declined all 10 absent questions. It surfaced both routes for all 10 paired conflict questions. The questions informed tuning. These results describe a small fixture set, not expected production accuracy.

The public browser edition uses separate browser-side search. This repository includes its retrieval test fixtures under `checks/browser`. Use synthetic data for demonstrations. The local accounts stack has no managed identity service, distributed quotas or public availability guarantee.

## Explore the implementation

- [Import worker](src/main/java/com/documind/sources/ImportQueue.java) and [route comparison](src/main/java/com/documind/drift/RouteComparator.java)
- [Hybrid search](src/main/java/com/documind/knowledge/HybridSearch.java) and [answer selection](src/main/java/com/documind/knowledge/KnowledgeService.java)
- [Reliability design](docs/blueprint/M5-operations.md), [release rehearsal](docs/blueprint/M5-release.md) and [detailed backend reference](REFERENCE.md)
- [Workflow checks](.github/workflows/verify.yml) and [browser regression scripts](checks)


## API documentation checks on pull requests

The existing GitHub Actions Maven verification runs `ProjectApiContractTest` on pushes and pull requests. The first covered API is [Projects](docs/projects-api.md). Run `./mvnw -Dtest=ProjectApiContractTest test` locally without Docker or a model.

Each Markdown heading pairs a controller method signature with one HTTP method and path. JavaParser reads the controller source. The test checks both directions so a new handler without a guide entry also fails. A mismatch reports both file locations and the expected route. Check gateway aliases before changing documentation.

This check covers literal Spring controller routes in ProjectController. It does not verify runtime routing, access rules, request bodies or response schemas.
