# DocuMind · Private PDF workspace

Run the application from the repository root. The accounts stack uses MySQL, Qdrant and a local Ollama server. Install Java 21, Docker Compose and Node 22.12+ first. Keep Ollama reachable from Docker.

~~~powershell
ollama pull nomic-embed-text
ollama pull llama3.2:3b
./mvnw.cmd -DskipTests package
./start-accounts.ps1
cd prototype
npm ci
npm run dev
~~~

Open [the account workspace](http://127.0.0.1:5187/) and choose **Get started**. The [sample workspace](http://127.0.0.1:5187/sample) is separate and uses browser memory. No Google sign-in, email verification or password reset is connected.

## Trace one question in the code

1. **Identity.** [Account.jsx](src/Account.jsx) submits credentials through [api.js](src/api.js). Spring Security handles form login, BCrypt verification and the session cookie. Fetching the session again after login picks up the new CSRF token. Only the theme preference is stored in local storage.
2. **Ingestion.** [DocumentService](../src/main/java/com/documind/service/DocumentService.java) validates a PDF, extracts text per page and splits it into chunks. The embedding service encodes those chunks. MySQL stores metadata, pages, chunks and embeddings. The original is kept outside the web root. The vector index is also written to Qdrant.
3. **Scope.** The React workspace sends a question and selected IDs to the project's questions endpoint. [KnowledgeCorpus](../src/main/java/com/documind/knowledge/KnowledgeCorpus.java) checks ownership and reads indexed chunks. Each passage keeps its document ID and one-based page number. A request can include up to six PDFs and 160 passages.
4. **Retrieval.** [KnowledgeService](../src/main/java/com/documind/knowledge/KnowledgeService.java) combines BM25 and cosine rankings with reciprocal rank fusion. This bounded multi-PDF path scores vectors in memory. The separate single-document search path uses Qdrant. Spring AI connects to Ollama for model inference.
5. **Grounding.** [EvidenceAnswer](../src/main/java/com/documind/knowledge/EvidenceAnswer.java) checks model-selected excerpts against candidate text. An exact quote establishes that the text exists. It cannot establish that it fully answers the question. The UI distinguishes verified excerpts from related search hits.
6. **Opening a citation.** The response uses one-based citation numbers. [Workspace.jsx](src/Workspace.jsx) looks up the corresponding hit, requests the original PDF by ID and converts the page to a zero-based viewer index. [Reader.jsx](src/Reader.jsx) uses PDF.js to render the page and highlight matching text runs. Different PDF text encodings can prevent a highlight.
7. **History.** The server saves each response against the personal project. The UI retrieves the latest ten questions. Each question runs independently. Contextual follow-ups, semantic conflict detection and version revalidation remain separate modules.

## Verify locally

From the repository root with the accounts server and Vite running, run `node checks/account-workspace.cjs` with Playwright and Chromium installed. The test creates synthetic local users and uploads the two sample PDFs. It checks a real two-document answer, opens a citation, reloads the page, signs out, tests access from a different account and signs in again. Its inference assertion requires a running model.

For a manual interview walkthrough, upload both PDFs from `samples/`, select both under **Sources**, then ask “Where is the extracted page text stored?” Open a citation and compare the highlighted evidence with the answer. Log out and back in to demonstrate persistence.
