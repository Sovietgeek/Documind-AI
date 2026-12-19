# M2 · Source explorer
18 December 2026 · Accounts edition · Java 21 and JavaParser

## Two-minute walkthrough
1. Open the [local app](http://localhost:8081/), sign in and create **Atlas API**. Expand **Source explorer**.
2. Enter v1. Select [AuthController.java](fixtures/AuthController.java) and [README-v1.md](fixtures/README-v1.md) together. Alternatively import the provided Atlas-v1.zip. Only use source files you are authorized to store. Exclude credentials and private configuration.
3. Look at the file viewer. Choose the guide and handler in the two dropdowns. The guide says POST /api/users/register on line 18. The class prefix at line 9 and method path at line 12 compose POST /api/v1/auth/register.
4. Repeat with v2 and the same controller plus [README-v2.md](fixtures/README-v2.md). The paths now agree. Switch back to the first revision to show that the old lines are preserved. Importing identical inputs again selects the original revision and keeps its first label.

The preview is manual. M3 will store bindings and classify differences, including cases where a gateway rewrites the application path. This screen does not identify live production URLs.

## Follow the request in code
|Step|File under src/main/java/com/documind/sources|Responsibility|
|---|---|---|
|1|SourceController.java|Receive authenticated multipart input and check project access before analysis.|
|2|SnapshotReader.java|Validate input, sort paths and hash the manifest. Parse in memory without executing builds or writing archive entries to disk.|
|3|RouteExtractor.java|Extract explicit Markdown claims and Java annotation nodes. Preserve declaration signature and evidence lines.|
|4|SourceService.java|Check access again, lock the project row, return a matching digest if present, otherwise save all files and evidence in one MySQL transaction.|
|5|src/main/resources/static/sources.js|Load revision metadata first and fetch file bodies when opened. Display code using textContent.|

V6 adds source_revisions → source_files → route_evidence. Every revision belongs to a project. A file inherits scope from its revision. Project, revision and file must match on file reads. The existing PDF library is unchanged. All three tables live in MySQL. Qdrant and the model are not called for these operations.

### Contract
Use the session CSRF header for writes. All paths below are relative to /api/v1/projects/{projectId}.

|Request|Result|
|---|---|
|POST /imports with release and repeated files fields|200 with revisionId on creation or retry|
|GET /revisions|Newest first, release label, digest, file count and skipped count|
|GET /revisions/{id}|File summaries and route evidence, including unsupported annotations|
|GET /revisions/{id}/files/{fileId}|Original decoded UTF-8 text for a successfully parsed file|

Invalid snapshots return 422. Skipped files keep a reason and no body. A successfully parsed controller with unsupported mappings keeps its text. Inaccessible resources return 404. The routes are disabled in shared demo mode.

## Choices and limits
- This milestone uses a bounded synchronous import. The earlier 202 job API is a proposal. The M1 lease store is not connected to imports. For bigger repositories move analysis to workers and add progress reporting.
- A full snapshot accepts direct Java and Markdown files or one ZIP containing those extensions. Maximum 10 MiB uploaded, 40 MiB expanded, 1 MiB per file, 500 ZIP entries including directories and 2,000 evidence rows. Use a ZIP for nested paths. A folder with unrelated files should be curated before export.
- SHA-256 identity includes parser version, sorted names and raw file hashes. Changing a line ending or path creates a new revision. A release label is user input, not a verified Git commit. Duplicate parsing can occur before the project lock. Persistence is idempotent.
- Spring extraction uses annotation syntax. It does not resolve imports, build a Spring context, evaluate constants or infer custom composed annotations. Class names with the same annotation spelling can produce false positives. Inheritance and custom routes may be missed. Review unsupported cases before drawing conclusions.
- Markdown extraction recognizes explicit standalone uppercase HTTP method and path lines. Arbitrary prose, tables and OpenAPI documents are outside this extractor. Heading labels and handler signatures help humans choose a pair. A language model may suggest pairings later.
- Original source text remains in the local MySQL volume. No source deletion UI exists yet. Use the supplied synthetic files for a public portfolio demonstration.

## Interview practice
**Why an AST?** “Annotation multiline ho sakti hai. AST mein class aur method alag nodes hain. Unke literal paths combine karke Java declaration aur line numbers dono dikha sakta hoon. Dynamic value resolve nahi hui toh reason show karta hoon.”

**What happens on two identical requests?** “Parsing transaction se pehle hoti hai. Save ke time project row lock karta hoon aur digest recheck karta hoon. Same project aur digest par unique constraint bhi hai. Isliye duplicate revision create nahi hota.”

**Where is GenAI useful?** “Route composition deterministic hai. LLM ko free-text explanation aur suggested corrections ke liye use kar sakte hain. Evidence ka source aur line number parser se aata hai.”

## Reproduction
Start the test dependencies with docker compose up -d --wait. Run the Maven wrapper with package. Start the local accounts stack with start-accounts.ps1. Run node checks/source-explorer.cjs with Playwright and Chromium installed to exercise the real UI. This browser check registers a synthetic account and persists a sample project.

## Verification · 18 December 2026
155 Java tests passed with no skips. The separate browser edition passed 8 search tests. The local Chromium test passed on the rebuilt accounts container after correcting a signup form method collision. It registered an account, created a project, imported direct files twice, uploaded the v2 ZIP, selected both evidence pairs, revisited v1 and checked for horizontal overflow at 360 px. No public deployment was changed.
