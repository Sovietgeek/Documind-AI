# Local retrieval study

Atlas v1 plus both bundled PDFs, one run per prompt. Synthetic diagnostic samples share the same corpus. No held-out production accuracy is implied.

| Questions | Count | BM25 Recall@5 | Vector Recall@5 | RRF Recall@5 | Answers returned |
|---|---:|---:|---:|---:|---:|
| answerable | 10 | 100.0% | 100.0% | 100.0% | 7 |
| conflicting | 10 | 95.0% | 95.0% | 100.0% | 6 |
| ambiguous | 10 | — | — | — | 1 |
| absent | 10 | — | — | — | 1 |

Recall is the mean fraction of labelled locations retrieved per question. A conflicting question expects both extracted route records. Only the first two groups have gold locations. Responses on absent questions need review. A saved excerpt can be unrelated even when its location is valid.

Hybrid requests 40/40. Conflicting prompts with a paired warning 10/10. End-to-end p50 654 ms and p95 1180 ms after browser warm-up.

## Per-question results

| Group | Question | Outcome | Extracted evidence |
|---|---|---|---|
| answerable | Where is the extracted page text stored? | ANSWERED | Text is extracted page by page and stored in MySQL. (documind-sample.pdf · PDF #5 p.2) • Open GET /api/v1/documents/{id}/chunks to inspect chunk text, page numbers, and token counts. (documind-phase3-sample.pdf · PDF #6 p.3) |
| answerable | How are uploads validated? | INSUFFICIENT_EVIDENCE | — |
| answerable | How many pages of selectable text does the sample contain? | ANSWERED | It contains three pages of selectable digital text. (documind-sample.pdf · PDF #5 p.1) |
| answerable | How are page numbers preserved? | ANSWERED | Each page is chunked independently so every chunk keeps its source page number. (documind-phase3-sample.pdf · PDF #6 p.1) |
| answerable | What does an embedding map text to? | ANSWERED | An embedding maps text to a numeric vector. (documind-phase3-sample.pdf · PDF #6 p.2) |
| answerable | Which metadata is stored beside each vector? | ANSWERED | Phase 3 stores provider, model, dimensions, and vector hashes beside every vector. (documind-phase3-sample.pdf · PDF #6 p.2) |
| answerable | Which endpoint inspects token counts? | INSUFFICIENT_EVIDENCE | — |
| answerable | What is the default local provider like? | ANSWERED | The default local provider is deterministic and offline. (documind-phase3-sample.pdf · PDF #6 p.3) • Phase 3 stores provider, model, dimensions, and vector hashes beside every vector. (documind-phase3-sample.pdf · PDF #6 p.2) |
| answerable | How is each page chunked? | ANSWERED | Each page is chunked independently so every chunk keeps its source page number. (documind-phase3-sample.pdf · PDF #6 p.1) • Page numbers are preserved as 1-based values. (documind-sample.pdf · PDF #5 p.3) |
| answerable | Which model is recommended for production? | INSUFFICIENT_EVIDENCE | — |
| conflicting | What path should I use to register a user? | ANSWERED | Spring mapping · demo.AuthController.register() → POST /api/v1/auth/register (#8 · AuthController.java L9–13) |
| conflicting | Does the registration guide agree with the Spring mapping? | INSUFFICIENT_EVIDENCE | — |
| conflicting | Compare POST register paths in the guide and controller. | ANSWERED | ## Integration guide (#8 · README-v1.md L1–19) • Spring mapping · demo.AuthController.register() → POST /api/v1/auth/register (#8 · AuthController.java L9–13) |
| conflicting | Which endpoint handles registration in AuthController versus README? | ANSWERED | Spring mapping · demo.AuthController.register() → POST /api/v1/auth/register (#8 · AuthController.java L9–13) • public class AuthController { (#8 · AuthController.java L1–15) |
| conflicting | Is POST /api/users/register declared in the controller? | ANSWERED | Guide · Register user → POST /api/users/register (#8 · README-v1.md L18–18) • Spring mapping · demo.AuthController.register() → POST /api/v1/auth/register (#8 · AuthController.java L9–13) |
| conflicting | Do the documented and implemented register routes match? | INSUFFICIENT_EVIDENCE | — |
| conflicting | What URL is used for register user? | ANSWERED | Guide · Register user → POST /api/users/register (#8 · README-v1.md L18–18) • Spring mapping · demo.AuthController.register() → POST /api/v1/auth/register (#8 · AuthController.java L9–13) |
| conflicting | How does the API guide describe registration versus the code? | ANSWERED | Guide · Register user → POST /api/users/register (#8 · README-v1.md L18–18) • Spring mapping · demo.AuthController.register() → POST /api/v1/auth/register (#8 · AuthController.java L9–13) |
| conflicting | Show the declared and documented POST endpoints. | INSUFFICIENT_EVIDENCE | — |
| conflicting | What is the mismatch in the register path? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | What version should we deploy? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | Which model is best? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | What is the correct path? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | How is the API used? | ANSWERED | Spring mapping · demo.AuthController.register() → POST /api/v1/auth/register (#8 · AuthController.java L9–13) |
| ambiguous | What does this sample demonstrate? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | Which provider should we pick? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | How does verification work? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | What is the current phase? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | Which document is authoritative? | INSUFFICIENT_EVIDENCE | — |
| ambiguous | What should I change? | INSUFFICIENT_EVIDENCE | — |
| absent | How much does the service cost? | INSUFFICIENT_EVIDENCE | — |
| absent | When does the session expire? | INSUFFICIENT_EVIDENCE | — |
| absent | What is the maximum PDF size in megabytes? | INSUFFICIENT_EVIDENCE | — |
| absent | What is the production database password? | INSUFFICIENT_EVIDENCE | — |
| absent | What is the support email address? | INSUFFICIENT_EVIDENCE | — |
| absent | Which Java version is required? | INSUFFICIENT_EVIDENCE | — |
| absent | What HTTP status does registration return? | INSUFFICIENT_EVIDENCE | — |
| absent | How many requests per second are allowed? | INSUFFICIENT_EVIDENCE | — |
| absent | What is the vector dimension count? | ANSWERED | Phase 3 stores provider, model, dimensions, and vector hashes beside every vector. (documind-phase3-sample.pdf · PDF #6 p.2) |
| absent | Which cloud region stores uploads? | INSUFFICIENT_EVIDENCE | — |
