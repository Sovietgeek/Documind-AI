# DocuMind AI

[![Verify DocuMind](https://github.com/Sovietgeek/Documind-AI/actions/workflows/verify.yml/badge.svg)](https://github.com/Sovietgeek/Documind-AI/actions/workflows/verify.yml)

**Which API can a new developer trust when the guide and the code disagree?** DocuMind pairs Markdown instructions with Spring MVC handlers, tracks changes across releases and lets engineers inspect the evidence behind a proposed correction.

[Try the public walkthrough](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/review.html) · [Browser PDF search](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/) · [Measured results](docs/blueprint/M5-evaluation.md) · [Run locally](#run-locally)

The public walkthrough uses fictional snapshots and runs entirely in the browser. This repository contains the Java application. Run it locally for authenticated projects, JavaParser, background processing and Spring AI inference.

[Watch the 30-second local Java and Ollama run](docs/blueprint/DocuMind-review.webm) · [VM deployment and cost assessment](docs/blueprint/M7-hosting.md)

![Atlas guide and Spring handler in the review workspace](docs/blueprint/M8-evidence.png)

[90-second demo, interview questions and release checks](docs/blueprint/M8-release.md) · [Latest Atlas evaluation](docs/blueprint/M8-evaluation.md)

## Lightweight Railway service

[Run the Spring route checker](railway/README.md) to compare a pasted controller and guide without a database. The Java service shares the same route extractor as the accounts application.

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

Open [localhost:8081](http://localhost:8081/) and create a local account. Create a project, import Atlas v1, then select the guide and handler in **API review → Evidence**. Use **Save pair & check**. Upload the two [example PDFs](samples) and open **Ask this project**. Try “Where is the extracted page text stored?” and inspect the cited page. No paid model key is needed.

## Evidence and limits

The local suite includes 171 Java tests and eight browser retrieval tests. On a repeated synthetic diagnostic the final selector answered 8 of 10 answerable questions and declined all 10 absent questions. It surfaced both routes for all 10 paired conflict questions. The questions informed tuning. These results describe a small fixture set, not expected production accuracy.

The public browser edition uses separate browser-side search. This repository includes its retrieval test fixtures under `checks/browser`. Use synthetic data for demonstrations. The local accounts stack has no managed identity service, distributed quotas or public availability guarantee.

## Explore the implementation

- [Import worker](src/main/java/com/documind/sources/ImportQueue.java) and [route comparison](src/main/java/com/documind/drift/RouteComparator.java)
- [Hybrid search](src/main/java/com/documind/knowledge/HybridSearch.java) and [answer selection](src/main/java/com/documind/knowledge/KnowledgeService.java)
- [Reliability design](docs/blueprint/M5-operations.md), [release rehearsal](docs/blueprint/M5-release.md) and [detailed backend reference](REFERENCE.md)
- [Workflow checks](.github/workflows/verify.yml) and [browser regression scripts](checks)


## API documentation checks on pull requests

GitHub Actions runs `ApiContractTest` on pushes and pull requests. Run `./mvnw -Dtest=ApiContractTest test` locally without Docker or a model.

The test scans Java files under `src/main/java` and compares Spring mappings with the checked-in [Projects guide](docs/projects-api.md) and [Spring API reference](docs/spring-api.md). It discovers new controllers without a filename convention. Tests never regenerate the guides.

To document a handler, add a heading with its fully qualified class and method signature in a `*-api.md` file under `docs`. Put one HTTP method and path on a separate line below it. Follow the existing parameter type spelling. The signature keeps same-named controllers in different packages distinct.

The check reports missing, stale and duplicate entries together. For a mismatch it shows both locations and routes. Confirm gateway aliases before editing. This is a static comparison across profiles. It covers literal routes on directly annotated Spring controllers. Custom annotations, runtime routing, access rules, request bodies and response schemas are outside its scope.

## Import a public GitHub repository

In the local accounts app, open a project and choose **API review** (then **＋ Import** if a revision already exists). Paste `https://github.com/Sovietgeek/Documind-AI` into **Public GitHub repository or pull request** and select **Import from GitHub**. The default branch is fetched once per submission. Choose a guide entry and handler to review, then use **Save pair & check**. Import again after a change to recheck saved pairs.

The authenticated endpoint validates ownership before downloading a ZIP from a fixed GitHub host. Redirects are disabled. It reads only Java and Markdown files in memory, strips the archive root and queues the existing snapshot parser. Imported code is never built or run. The release label includes a short commit ID when available and falls back to HEAD. Identical selected content reuses the earlier revision.

Limits are 10 MiB compressed, 5,000 archive entries, 500 selected files, 1 MiB per selected file and 10 MiB total selected content. Larger repositories can use a curated local upload. Private repositories, branch selectors and webhook sync are outside this version. The browser-only demo has no repository importer.

For an optional real network check with the test databases running, use `./mvnw -Dgithub.live=true -Dtest=AccountIntegrationTest#importsPublicDefaultBranchIntoPrivateProject test`. Normal CI uses local ZIP fixtures.

## Review a public pull request

Paste [DocuMind PR #1](https://github.com/Sovietgeek/Documind-AI/pull/1) into the GitHub import field in a dedicated project. The server downloads the pull head from GitHub. It does not merge or execute the code. Reimport to refresh after a push.

The **Changed sources** panel shows Java and Markdown files from the PR comparison. Search either side of a rename, inspect additions and deletions, and select an available file to open its imported contents. Removed files are visible as metadata. The GitHub comparison link uses the imported base and head commits. Review counts below the panel still describe the full snapshot. They do not represent GitHub approvals.

DocuMind checks the archived commit against the PR head before requesting a three-dot comparison. It stores the base and merge-base IDs, counts and source-file metadata with the import job. It discards patch text. A changed head, missing commit, mismatched file count, unavailable API, more than 300 changed files or an API response over 4 MiB leaves full snapshot review available without a partial comparison. GitHub API requests use no credentials. Reimport to retry or refresh older snapshots.

Identical source content shares review history. Up to ten recent distinct GitHub origins appear per snapshot. Each origin uses its most recent successful import.

Select **Needs review**, **To correct**, **Fixed** or **Unresolved** to filter active pairs. Select the same tile again to clear it. Confirmed mismatches count as corrections until the source changes. Open **Quality** to find unmatched routes across the revision. Zero reviewed pairs does not guarantee documentation coverage.

Set `CHECK_PUBLIC_PR=1` when running the source explorer browser check to include a live public PR import.

## Review and export a route correction

1. Import Atlas v1 in the accounts app and pair the registration guide with the Spring handler.
2. Select **Explain & draft**. Inspect the original Markdown line, suggested change and Spring source location. Verify the release and gateway configuration.
3. Confirm a real mismatch with a reason. Reopen **Explain & draft** on the latest snapshot and choose **Download corrected Markdown**. Review the downloaded copy before committing it yourself.

Spring AI receives the two route strings for explanation and suggested wording. A local check requires both literal routes and rejects additional route-like text. That check cannot establish whether the prose is true. Missing or rejected output gets a labelled rule-based explanation.

Java builds the edit from the stored evidence independently of the model. The export is based on the imported UTF-8 snapshot and changes one route per copy. It retains supported list markers, inline code formatting and line endings. Ambiguous lines require manual editing. Historical and unconfirmed findings are preview-only. No GitHub write permissions are used.

Run `node checks/source-explorer.cjs` with Playwright and the local accounts stack to verify the download, original snapshot, review history and mobile layout.

## Review workspace

Use **Overview** to create or switch projects. Open **API review** to import a snapshot. The revision selector changes the evidence, metrics and decisions together.

- **Evidence** shows the Markdown and Spring source side by side. Select both entries, then save the pair on the current revision.
- **Quality** compares distinct HTTP method and case-sensitive path pairs. For example, if two of four Spring routes match two of three documented routes, coverage is 50% from code and 66.7% from the guide. Scan issues or an empty denominator give N/A. Filter unmatched routes, inspect the source lines or download JSON. A reviewer can accept a gateway alias without changing the literal match rate.
- **Decisions** shows findings, proposed corrections and history. Select a metric to filter this view. **Inspect lines** returns to the original pair.
- **Files** loads the selected source on demand. A changed-file link opens its imported text here.

Use Left, Right, Home and End on the view buttons. On narrow screens open **Menu** to change workspaces and press Escape to close it. **Ask project** combines project evidence with selected PDFs. **PDF workspace** opens a single document.

## AI evaluation

Open **AI evaluation** in the accounts sidebar or [explore the public results](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/evaluation.html). Compare three saved Atlas runs, inspect missed reference answers and review warnings outside the conflict group. [Scoring rules and reproduction steps](docs/blueprint/M8-evaluation.md) explain the sample sizes and limitations.
