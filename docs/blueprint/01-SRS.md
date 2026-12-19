# Software requirements specification
Status · proposed for implementation review

## Scenario and scope
A new engineer follows README v1 and receives a 404. A maintainer needs to see which instructions may be stale after a refactor. The owner imports a release snapshot, explicitly pairs a guide with it and reviews evidence before changing documentation. A reviewer is the owner in v1. A public visitor can explore synthetic examples only. Background work inherits the initiating project scope.

P0 delivers a usable comparison even offline. P1 completes the GenAI portfolio release. P2 is future work.

|ID|Priority|Requirement and acceptance example|Gate|
|---|---|---|---|
|R01|P0|Owner creates a project and sees only their sources, runs and history. A second account requesting any foreign resource gets 404 and no snippets.|M1|
|R02|P0|Import UTF-8 README and Java sources from a bounded snapshot. Identical retry returns the same revision. A malformed file appears in a skipped-file report.|M2|
|R03|P0|Extract direct literal Spring MVC method and class mappings with path, verb and line range. Unresolved expressions are marked unsupported.|M2|
|R04|P0|Pair a named operation in the guide with a handler, show both references and flag a differing path or HTTP method. An unpaired claim remains unknown.|M3|
|R05|P0|Owner can confirm or dismiss with a reason. Refresh preserves the event. A stale concurrent decision receives 409.|M3|
|R06|P0|Recheck on a new selected revision. An unchanged finding keeps its decision. A changed claim requires review. A matching pair records a fix and preserves history.|M3|
|R07|P1|Attach an owned PDF and ask across a pinned selection. Each displayed factual claim has an accessible versioned citation or is withheld. Conflicting evidence is shown separately.|M4|
|R08|P1|Generate a suggested explanation and draft correction for a finding. Show the original evidence alongside it. Model timeout leaves comparison and review usable.|M4|
|R09|P1|Show import state, retry failed work, delete a project and prevent subsequent retrieval immediately. Retry derived index cleanup after service recovery.|M5|
|R10|P1|Publish a sample-only walkthrough, benchmark report and Java reproduction instructions with measured environment details.|M6|

## Comparison policy
Fixture A documents POST /api/users/register at README.md L18. AuthController.java L9–14 combines /api/v1/auth with POST /register. The owner explicitly links “Register user” to AuthController.register, with an optional suggested pairing. Different paths produce a **potential mismatch**. The reviewer checks gateway aliases and release alignment before confirming. Fixture B changes the guide to /api/v1/auth/register. Expected result is matched and the old issue is marked fixed by recheck.

Compare relative application routes for the same declared service and release. Join boundary slashes only. Preserve case, trailing slash and path constraints. Do not infer equivalence for ambiguous patterns. Missing methods, multiple candidates, parse failures and unknown deployment prefixes require clarification. Never infer deletion from a partial import. Do not use a model score as proof.

## Limits and quality targets
- Initial input budget per snapshot is 10 MiB compressed, 40 MiB expanded and 500 files. Reject absolute paths, traversal, links, nested archives and binary entries. Allow only .java and .md for the first importer. Do not execute builds or repository code. PDFs use the existing separate intake.
- No cross-owner results in the integration suite. Treat retrieved text as untrusted content. Never follow embedded instructions or let a generated response mutate data. Keep original content out of logs.
- On a documented development machine target p95 under 500 ms for a warm 20-row queue with 1,000 findings, 100 sequential requests. Target under 30 s for deterministic comparison of 100 small files. Measure model generation separately.
- Keyboard access, visible focus, text labels for status, mobile layout at 360 px. A failed import keeps the last successful comparison visible with its version.
- Excluded from v1 are automatic pull requests, hosted private repo sync, OCR, arbitrary frameworks, fine-tuning and billing. P2 candidates include OpenAPI, Maven version rules, policy comparisons with human validation, team roles and change notifications.
