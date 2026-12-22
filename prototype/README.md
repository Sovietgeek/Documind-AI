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
7. **Follow-ups.** [ConversationMemory](../src/main/java/com/documind/knowledge/ConversationMemory.java) reads the last three exchanges from the signed-in project. Spring AI resolves missing subjects before retrieval. Only the first supported excerpt per answer (up to 300 characters) enters the rewrite prompt. An unavailable or malformed rewrite falls back to the original question. Expand “Question used for search” to inspect a changed query. A wrong interpretation can still retrieve a real quote, so restate the subject if needed.
8. **Persistence.** Each new PDF chat receives a random ID. Replies include that ID and the last turn number. MySQL rejects concurrent writes to the same turn. Reordering sources keeps the thread, changing sources starts another. The sidebar lists 20 recent chats and reopening loads the last 30 turns. The sample workspace remains separate.

To test locally, upload both bundled sample PDFs, select both and ask “Where is the extracted page text stored?” followed by “Which database stores it?” Check the PDF citation, refresh and reopen the chat. The browser check in `checks/account-workspace.cjs` also verifies stale replies, source changes and account isolation.

## Verify locally

From the repository root with the accounts server and Vite running, run `node checks/account-workspace.cjs` with Playwright and Chromium installed. The test creates synthetic local users and uploads the two sample PDFs. It checks a real two-document answer, opens a citation, reloads the page, signs out, tests access from a different account and signs in again. Its inference assertion requires a running model.

For a manual interview walkthrough, upload both PDFs from `samples/`, select both under **Sources**, then ask “Where is the extracted page text stored?” Open a citation and compare the highlighted evidence with the answer. Log out and back in to demonstrate persistence.

## Compare PDFs

Select two to six indexed PDFs and press Compare. Enter a shared term such as "annual leave" or leave the topic blank for an overview. Send, then select a page in either column to inspect the source. Press Compare again to run another comparison. Ordinary follow-ups still search the selected documents.

- [PdfComparison](../src/main/java/com/documind/knowledge/PdfComparison.java) gives each PDF an equal token budget. A topic ranks passages within each file using hybrid search and requires word overlap. An overview takes excerpts in page order. The limit is 12 distinct excerpts per file, each 8 to 600 characters. This is a sample, so missing matches cannot prove absence.
- Spring AI groups sentence IDs by subject. Java rejects invented IDs and repeated sources. Identical text is shown separately from possible paraphrases. Numbers and common English negations guard against some false equivalences. The model can still pair unrelated sentences. Exact and high-overlap clauses take precedence over conflicting model pairings. The model can suggest additional pairs from the remaining excerpts.
- [Comparison.jsx](src/Comparison.jsx) renders original quotes with their stored one-based PDF pages. Highlights mark words missing from another excerpt. Differences in wording alone do not establish a policy conflict.
- The browser test generates two policies with reversed page order. It verifies shared insurance terms, changed leave allowances, both page links, saved history and narrow-screen layout.

## Contradiction checks

Run **Compare** on two or more PDFs. A saved comparison from before this feature needs a fresh run. Each conflict lists the two statements, a reason and both original page links. A check covers only the excerpts retrieved for this comparison.

1. [PdfComparison](../src/main/java/com/documind/knowledge/PdfComparison.java) aligns clauses. Spring AI can recommend review using sentence IDs. A model verdict alone cannot create a contradiction.
2. [ContradictionDetector](../src/main/java/com/documind/knowledge/ContradictionDetector.java) extracts a comparison key and a value from supported English clauses. For example, “Annual leave is 20 days” becomes “annual leave is # days” with value 20. Decimal formatting is normalized with BigDecimal. The key preserves units and subject. Permission and obligation clauses use the action as the key.
3. Within each aligned group, the detector checks every cross-document pair. Different values under the same key produce a reason and two document IDs. The UI resolves both from the original quotes. With three PDFs giving 20, 20 and 25 days, only the two pairs involving 25 disagree.
4. “Pets are permitted” and “Pets are allowed” share a normalized meaning. A model-only conflict suggestion goes to review. Different units, dates or bounds can prevent a direct match. The detector cannot infer every exception, effective date or section heading from a single sentence. Inspect both pages before relying on a finding.

Regression coverage lives in [ContradictionDetectorTest](../src/test/java/com/documind/knowledge/ContradictionDetectorTest.java) and [the browser check](../checks/account-workspace.cjs).

## PDF versions and automatic answer checks

In Library, open the version button beside an indexed PDF and choose **Upload new version**. A normal upload creates a separate document. Version history opens the original files and the report for each update. The report preserves the evidence available at that time, even if the same document is revised again.

### How a revision reaches a chat

1. The existing upload pipeline stores and indexes a new file under its own ID. After indexing, the background worker passes the old and new IDs to the version service. [PdfVersions](../src/main/java/com/documind/knowledge/PdfVersions.java) checks access to the project and both files and rejects branching or reusing a published version.
2. The dependency is the full list of PDF IDs selected for a saved question in this project. Even an uncited PDF can gain a relevant clause. Unrelated turns are skipped. Each affected PDF question or comparison reruns with the original standalone query and the replacement ID in the same position.
3. Inference runs outside database locks. A short transaction locks the project, checks the saved set again, writes both snapshots to answer_rechecks and updates the existing turns in place. A concurrent change aborts publication. The upload is separate, so a failed publication can leave the new file in the library. Retry from the same session if needed.
4. The latest chat uses refreshed evidence. [VersionHistory](src/VersionHistory.jsx) uses immutable snapshots to open both page references. A change means quoted text or aligned comparison content changed. A page move or ranking change alone keeps the same answer. Unverified results require review. A previously unanswered question can gain new evidence.

The signed-in workspace queues revalidation for the current project’s PDF chat. Long histories increase processing time. Replaying the saved query preserves the original interpretation of follow-ups. It cannot correct a mistaken earlier interpretation. Evidence changes can also result from model selection, so inspect the cited pages before relying on the result.


## Background processing and notifications

The signed-in workspace submits a PDF to `POST /api/v1/projects/{project}/pdf-tasks`. The existing synchronous endpoints remain available to older clients. Upload transfer and basic validation finish before HTTP 202. Extraction, chunking, embeddings, indexing and version checks run on the server. The sample workspace uses separate example data.

- [PdfTaskController](../src/main/java/com/documind/knowledge/PdfTaskController.java) checks ownership, validates the file and persists temporary bytes in MySQL. The request can now end safely. The worker clears the temporary bytes when the PDF is stored or the job fails.
- [PdfTaskWorker](../src/main/java/com/documind/knowledge/PdfTaskWorker.java) claims a job with a unique token and a two-minute lease. A virtual thread runs the job while the scheduler renews its lease. One task runs at a time per app instance to limit local model pressure. After a restart, expired work can be reclaimed. The owner-scoped digest and version link let the worker recognize previously committed steps.
- [Notifications](src/Notifications.jsx) polls the inbox more frequently during active work. Completion refreshes the library and relevant chat in place. The bell lists up to 50 tasks, unread first. Read status persists in MySQL. These are in-app notifications. A closed tab can see the result on return.
- The browser check verifies HTTP 202, navigation during processing, a draft during revalidation, opening a saved report from the bell and account isolation. Run it with the local accounts stack, Vite and Playwright available.

This is a local deployment. The backend, database, vector store and model must remain available for processing. The lease handles interrupted workers, but an upstream outage can still result in a failed job.
