# DocuMind | Option C
Java + Spring AI

## Implementation walkthrough
Start with [M5 operations](M5-operations.md), [release rehearsal](M5-release.md) and [M5 results](M5-evaluation.md).

For the previous baseline see [M4 project knowledge](M4-knowledge.md), [initial diagnostics](M4-initial.md) and [repeat evaluation](M4-evaluation.md). The local accounts app includes private projects, Java and Markdown snapshots, drift review and project Q&A. The public browser edition has a separate feature set.

## Original proposal · 17 December 2026

**Can an engineer trust the integration guide for this release?** DocuMind links a documented claim to a specific source revision, highlights disagreements and remembers what a reviewer decided. The second use case is asking questions across those same sources with inspectable evidence.

1. [Requirements and acceptance tests](01-SRS.md)
2. [Architecture and API contracts](02-architecture.md)
3. [MySQL and search index design](03-data.md)
4. [Screen specifications](04-UI.md) and [interactive HTML mock](prototype.html) — open locally in a browser.
5. [Delivery, evaluation and interview rehearsal](05-delivery.md)

## Original baseline before M1
The Spring app has account sessions, PDF ingestion, page chunks, Qdrant retrieval, single-document questions, stored conversations and citations. Stored history does not imply conversational reasoning. Check the configured model profile before claiming semantic retrieval. The local hash profile is a test substitute. The separate [public demo](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/) runs browser-side search. It does not demonstrate a deployed Spring AI backend.

Everything below the baseline in this pack is proposed. No benchmark results are claimed. The examples are synthetic. The current AccountController declares POST /api/v1/register, so the fixture in this pack must stay separate from the actual repository.

## Product decision
A general assistant can compare files too. The reason to return here is repeatable checking on each revision, precise evidence, recorded decisions and a queue of unresolved changes. Test this with three developers using the same integration task with and without DocuMind. Record time to find the correct route, wrong answers and evidence opened. Alternate task order and use comparable fixtures. Treat a small pilot as directional feedback.

Start with a single owner's Java Spring MVC project. Add team permissions only when sharing is required. Keep the existing PDF workflow working throughout. No paid hosting, paid model API, or production data required.

[Read the M0 audit and real Ollama results](M0-audit.md)

[M1 implementation and regression results](M1-projects.md) supersede the original baseline for the local accounts app.

[M2 source explorer walkthrough](M2-sources.md) · [Atlas v1](Atlas-v1.zip) · [Atlas v2](Atlas-v2.zip)

[M3 documentation review and three-snapshot demo](M3-drift.md)
