# Logical database design
MySQL with Flyway is authoritative. Proposed schema only. Existing V1–V4 keep users, documents, document_pages, document_chunks, document_chunk_embeddings, conversations, messages and message_citations unchanged.

~~~mermaid
erDiagram
  USERS ||--o{ PROJECTS : owns
  PROJECTS ||--o{ SOURCES : contains
  SOURCES ||--o{ REVISIONS : versions
  REVISIONS ||--o{ EVIDENCE : locates
  PROJECTS ||--o{ BINDINGS : pairs
  PROJECTS ||--o{ RUNS : checks
  RUNS ||--|{ RUN_INPUTS : pins
  REVISIONS ||--o{ RUN_INPUTS : supplies
  PROJECTS ||--o{ FINDINGS : tracks
  FINDINGS ||--o{ OBSERVATIONS : records
  RUNS ||--o{ OBSERVATIONS : emits
  FINDINGS ||--o{ REVIEWS : audits
  PROJECTS ||--o{ JOBS : schedules
  PROJECTS ||--o{ ANSWERS : scopes
  ANSWERS ||--o{ ANSWER_REFS : cites
  EVIDENCE ||--o{ ANSWER_REFS : supports
~~~

## Proposed tables
Use BIGINT primary keys, UTC DATETIME(6) timestamps and project_id on every child. U means unique within a project. Enforce composite foreign keys (project_id, parent_id) to unique (project_id, id) on scoped parents. Hashes are BINARY(32). Use explicit status strings with constraints. Index all foreign keys.

|Table|Important fields|Constraints and indexes|
|---|---|---|
|projects|owner_id FK users, name, generation, deleted_at|owner_id, deleted_at, id|
|sources|source_key, kind, document_id nullable FK documents|U source_key. Verify PDF owner at attach and read|
|revisions|source_id, content_hash, release_label, commit_sha nullable, parse_state, index_state, parser_version|U source_id + content_hash + parser_version. ZIP hash identifies unverified snapshots|
|source_files|revision_id, path, body MEDIUMTEXT, hash|U revision_id + normalized path hash. Retain only accepted text|
|evidence|revision_id, file_id nullable, page_no nullable, line_start, line_end, kind, locator_hash, text, facts JSON|U revision_id + locator_hash. Require a page or a file span|
|jobs|kind, dedupe_key, state, attempts, available_at, lease_until, payload JSON, error_code|U dedupe_key. Global worker index state + available_at|
|bindings|operation_key, guide_anchor, handler_signature, version, approved_by|U operation_key + version. Immutable versions|
|runs|manifest_hash, rules_version, generation, state, finished_at|U manifest_hash + generation. Include binding versions in hash|
|run_inputs|run_id, revision_id|U run_id + revision_id|
|findings|operation_key, rule_key, status, current_fingerprint, lock_version|U operation_key + rule_key. Index project_id + status + id|
|observations|run_id, finding_id, binding_id, guide_evidence_id, code_evidence_id, outcome, fingerprint|U run_id + finding_id. Evidence nullable only for unknown|
|reviews|finding_id, observation_id, actor_id, decision, reason, created_at|finding_id + created_at. Append only|
|answers|question, manifest JSON, mode, outcome, claims JSON, model_digest|project_id + created_at|
|answer_refs|answer_id, claim_no, evidence_id, rank_no|U answer_id + claim_no + evidence_id|

Example facts JSON for a supported mapping
~~~json
{"verb":"POST","classPath":"/api/v1/auth","methodPath":"/register","handler":"demo.AuthController.register()"}
~~~

## Lifecycle and consistency
- Finding identity follows the operation. Fingerprint normalized claim, mapping, binding and rule version, excluding unrelated edits and line shifts. First difference opens NEEDS_REVIEW. A decision records CONFIRMED or DISMISSED. Equal fingerprint on consecutive differences retains the decision. A changed difference or regression after FIXED reopens review. MATCH closes an existing difference. UNKNOWN leaves prior decisions intact and marks current verification unavailable.
- Qdrant payload includes owner, project, revision, evidence and model digest. Lucene stores the same filters plus searchable text. Partition by embedding schema and use deterministic point IDs. Never reuse the legacy PDF collection without scope filters.
- Delete sets deleted_at and enqueues cleanup atomically. Block reads and writes, cancel pending jobs, remove index entries and purge children in dependency order. Preserve separately owned original PDFs. Retry cleanup and reconcile late writes. Remove stale project copies when an original PDF is removed.
- Suggested migrations V5 projects and jobs, V6 sources and evidence, V7 comparisons and reviews, V8 answers and references. Confirm next free version before coding. No automatic attachment of existing PDFs. Test fresh install and upgrade from populated V4, duplicate imports, foreign project references and rollback using a disposable restored backup. Disable new endpoints for rollback and retain additive tables.
