# M3 · Documentation drift review
18 December 2026 · Local accounts edition · Java 21, Spring Boot and MySQL

## Demo in three revisions
Use a new project such as Atlas Review. Existing M2 snapshots can be inspected, but only the newest revision accepts a pairing. Start the [accounts app](http://localhost:8081/) and expand Source explorer. Import each ZIP separately with its own release label.

|Snapshot|Action|What to look for|
|---|---|---|
|[Atlas v1](Atlas-v1.zip)|Choose Register user and demo.AuthController.register(), then Save pair & check.|The guide lists POST /api/users/register and the class and method compose POST /api/v1/auth/register. Review the direct-call scope, enter a reason and confirm.|
|[Atlas v2](Atlas-v2.zip)|Import without choosing a new pair.|The saved pair rechecks during import. The revised guide matches. The check is FIXED and history retains the original decision.|
|[Atlas v3](Atlas-v3.zip)|Import and inspect README line 9 before deciding.|The old route reappears. The system opens a fresh review. This fictional guide specifies an external gateway alias. Dismiss with that reason if the rewrite is verified.|

Reviewing older revisions is read only. An identical upload selects its original revision. To test a regression, use v3 rather than uploading exactly the same v1 bytes. Retire a wrong pairing to stop future checks, then save the correct one. The previous events stay in history.

## How it works
1. SourceService saves a complete immutable snapshot. A duplicate digest returns early. New evidence and checks commit together under the project row lock.
2. DriftService binds a unique heading to a unique qualified method signature. It accepts only supported evidence from the selected project's latest snapshot. Binding a pair immediately creates its first check. A method rename or an ambiguous heading requires a human to re-pair.
3. RouteComparator is plain Java. It compares HTTP verbs and paths exactly, including case and trailing slashes. Nonidentical paths containing placeholders, wildcard syntax or query strings are left unresolved.
4. DriftService stores a row for each active binding on new imports. The fingerprint includes rule version, verbs and paths. It excludes line numbers and unrelated edits. The last non-unknown state drives the next transition.
5. The browser displays unpaired routes lacking an exact opposite-side verb and path as possible gaps. This count is a hint, not proof of missing documentation. It is computed for the current snapshot and is separate from saved checks.

|Input|Next state|
|---|---|
|First complete match|MATCHED|
|New difference, changed difference or difference after a fix|NEEDS_REVIEW|
|Owner decision with required reason|CONFIRMED or DISMISSED|
|Same difference on a subsequent snapshot|Carry the previous decision|
|Previously different pair now matches|FIXED|
|Skipped file, unresolved pair or ambiguous path pattern|UNKNOWN, preserving the earlier decision in history|

## Data and API
Flyway V7 adds route_bindings, route_checks and route_reviews. Each check references its revision and available evidence IDs. Reviews are separate append-only decisions with a check ID primary key. The API scopes requests through ProjectService. Project writes and imports use the same row lock. A stale revision or second decision returns 409. A foreign project returns 404. Requests use session authentication and CSRF for writes.

Under /api/v1/projects/{project}/drift

|Method|Path|Input|
|---|---|---|
|GET|base|Checks and review events in reverse revision order|
|POST|/bindings|revision, guideId, codeId|
|POST|/checks/{id}/reviews|revision, decision, reason|
|POST|/bindings/{id}/retire|revision|

## Scope and trade-offs
Only explicit pairs produce tracked mismatches. There is no LLM inference, automatic repository editing or runtime gateway verification in this step. A changed business description alone does not change the route fingerprint. Retire and re-pair if an unchanged route now has different semantics. Full history is fetched per project and rechecks run synchronously. For large histories, paginate reads and move heavy work to leased workers with revision fencing. Coverage currently considers Java and Markdown evidence only.

## Interview explanation
“Pehle developer guide aur handler ka relationship confirm karta hai. Phir Java har naye snapshot par HTTP method aur path compare karta hai. Same mismatch ko dobara review karne ki zaroorat nahi hoti. Route change hua toh review reopen hota hai. Missing file ko fix maan lena galat hota, isliye us case mein Unknown dikhata hoon.”

For a live walkthrough show the three snapshots, the saved reason, and a cross-project access test. Explain how exact checks complement future AI explanations. Do not claim production traffic validation or measured time savings.

## Verification
159 Java tests passed. Eight browser-edition search tests passed separately. The Chromium test against localhost port 8081 covered pairing, confirmation, duplicate upload, automatic fix, regression, dismissal, historical read-only controls and a 360 px horizontal overflow check. The test created a synthetic local account with a sample project.
