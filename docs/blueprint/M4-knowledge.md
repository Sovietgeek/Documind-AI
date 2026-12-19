# M4 · Project knowledge assistant

## Interview demo
1. In the [accounts app](http://localhost:8081/), create a private Atlas Knowledge project. Import [Atlas v1](Atlas-v1.zip) and pair the guide with the registration handler. In Documentation review choose **Explain & draft**. Compare the generated explanation with the original evidence. Only the declared route is offered as the direct-call replacement.
2. Upload [the document management PDF](samples/documind-sample.pdf) and [the embedding PDF](samples/documind-phase3-sample.pdf) to your library. Open **Ask this project**. Choose the Atlas revision and tick both PDFs. This is per-question selection. PDFs remain private library items, not permanently attached to the project.
3. Ask “Where is the extracted page text stored?” Open the cited passage. Compare keyword and vector ranks with the final ordering. Repeat with “What does an embedding map text to?” and inspect the second PDF.
4. Ask “Compare POST register paths in the guide and controller.” A retrieved paired route can trigger a separate panel with both declarations and the review state. The application cannot infer the gateway setup.
5. Ask an unrelated question. Look for insufficient evidence and inspect any returned excerpts. Use Recent questions to revisit the last ten saved responses for this project. New questions have no implicit conversation memory.

## Request path
~~~mermaid
flowchart LR
  U[Project and selected inputs] --> A[Session owner check]
  A --> C[MySQL snapshot and PDF evidence]
  C --> B[BM25]
  C --> V[Cosine similarity]
  B --> F[Reciprocal rank fusion]
  V --> F
  F --> E[Top five passages]
  E --> L[Spring AI sentence selection]
  L --> J[Java ID and overlap checks]
  J --> R[Answer and citation history]
  E --> D[Paired route warnings]
  D --> R
~~~

Under src/main/java/com/documind/knowledge

|Class|Responsibility|
|---|---|
|KnowledgeController|Session-scoped question, history and draft endpoints|
|KnowledgeCorpus|Validate one optional revision and up to six owner-scoped PDFs, then gather spans from MySQL|
|HybridSearch|BM25 using k1 1.2 and b 0.75, positive cosine similarities, top 20 per list and reciprocal rank fusion|
|EvidenceAnswer|Build a numbered list under the configured token estimate and reject invented IDs|
|ProjectModel|Bound concurrent model work and apply timeouts|
|KnowledgeService|Coordinate retrieval, validation, conflict lookups and persistence|
|DriftDrafts|Generate a review-only explanation and obtain the direct-call route from Java evidence|

The project API accepts POST /api/v1/projects/{project}/questions with a session CSRF header. Substitute actual owned IDs in this example.

~~~json
{"question":"Which method registers a user?","revision":12,"documents":[21,22]}
~~~

GET the same path for recent history. POST /api/v1/projects/{project}/drift/checks/{check}/draft for the explanation and replacement. History snapshots include question, selected IDs, returned excerpts, rankings and any paired warning. Flyway V8 stores them as JSON under project_answers. The ten-item history menu limits reads. It is not a retention policy. Use synthetic data for demonstrations.

## Design choices
- BM25 helps exact identifiers. Vectors can help paraphrases. Their raw scores have different ranges. An item ranked 1 and 2 receives 1/61 + 1/62. An absent rank contributes zero. This is a ranking signal, not a probability.
- Existing single-PDF retrieval still uses Qdrant. Project search computes exact cosine over up to 160 selected passages in Java, reusing MySQL float vectors with matching provider, model and dimensions. Code and Markdown are embedded on demand. Larger selections are rejected. A production extension could persist a revision index and prefilter it by owner and revision.
- Code and Markdown use bounded line windows and separate JavaParser or guide facts. A Spring mapping fact is a derived declaration, not a verbatim line. The file viewer provides original evidence. Git commit identity is not verified.
- If embedding or inference is unavailable the UI can show BM25 only or search results only. The default hash provider skips semantic ranking. The local Ollama stack uses nomic-embed-text and llama3.2:3b. No hosted model is required.
- Extractive Q&A accepts at most two selected spans. It requires two shared terms when the question has at least two non-stopwords, keeps the strongest overlap among selected candidates and drops headings. This heuristic can reject good paraphrases. It cannot guarantee entailment or answer arbitrary cross-language questions. Model-generated drafts are untrusted suggestions. Java supplies both route strings and no repository write is performed. A route difference alone cannot prove a deployment defect.
- Every new question rechecks input ownership. PDF selection requires INDEXED status. Historical excerpts remain in project history even after switching selections. Source deletion and history retention controls are future work.

## Explain it in Hinglish
“User jis revision aur PDFs ko select karta hai, pehle main unka ownership check karta hoon. Keyword search aur vector search ko independently rank karta hoon. RRF unki positions combine karta hai. Model allowed evidence IDs choose karta hai. Java citation ko original page ya line se map karta hai. Agar model ne relevant sentence select nahi kiya, valid citation ke bawajood answer incorrect ho sakta hai. Isliye retrieval recall aur answer support alag measure karta hoon.”

## Reproduce
Run the Maven package goal with the default test stack up. Start the accounts stack using start-accounts.ps1. With Playwright and Chromium available run node checks/knowledge.cjs --evaluate from the repository root, then node checks/report.cjs. The test registers a synthetic account, imports the sample, exercises a real draft, and saves questions. The JSON report in target contains synthetic evidence only. The current scripts write M5 results. Archived M4 results use the earlier selector. Compare the [initial run](M4-initial.md) and [repeat evaluation](M4-evaluation.md). The same 40 prompts were used to diagnose and then retest the filter. These are regression diagnostics, not a held-out estimate.

## Review of the two runs
The initial answerable group returned seven responses. One of those selected the wrong page for the page-number question and several included a second unrelated sentence. In the final run, six responses answered the ten answerable questions and all six included the expected location. Four questions still need better answer selection. These cover upload validation, page numbering, the inspection endpoint and the production embedding model. Retrieval found the expected location for each.

The ten absent questions went from one unsupported response to zero. The ten ambiguous questions went from one answer to zero. The model declined more questions overall. Every conflicting question displayed the paired warning with both routes. Five also returned extracted claims. The class declaration in the AuthController versus README example is not sufficient evidence of a path on its own. Review the parsed mappings alongside it.

This small exercise checks the citation contract and exposes false refusals. It does not establish a general hallucination rate. A new corpus and independent human labels are needed before making broader quality claims. The next evaluation should compare a reranker with the current conservative selector on unseen samples.
