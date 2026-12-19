# Delivery and interview plan
One module per review. Estimates are focused work sessions of about two hours, assuming familiarity with the current app. Re-estimate after M1. Do not claim completion until each gate has evidence.

|Gate|Sessions|Build in order|Proof and interview prompt|
|---|---|---|---|
|M0 Baseline|2–3|Run existing Java tests, reproduce PDF ask with real local model, capture versions and one redacted trace. Create synthetic guide A/B and controller fixtures.|Save test output and screenshot. Why can a citation still be wrong?|
|M1 Ownership|3–5|V5 migration, project service, session-bound endpoints, project picker, worker lease test.|Two accounts cannot read or mutate each other's data. Duplicate job claim test passes. Why a modular monolith?|
|M2 Evidence|5–7|V6, bounded import, Markdown claim extraction, JavaParser adapter, source viewer, explicit binding UI with preview.|Assert paths and line numbers for literal, nested, ambiguous, unsupported and broken files. Why AST over regex?|
|M3 Review MVP|5–7|V7, persist bindings, comparator, review queue, optimistic locking, recheck on selected revision.|Demo mismatch → confirm → corrected guide → fixed → regression. Test late jobs and stale decisions. Why keep observations immutable?|
|M4 GenAI|7–10|V8, PDF adapter, BM25 baseline, vector baseline, fusion, grounded answer and draft, citations, model fallback.|Run held-out evaluation. Show one failed retrieval and one abstention. Where does Spring AI stop and your code begin?|
|M5 Reliability|4–6|Retry, deletion and reconciliation, telemetry, accessible UI, load and failure tests.|Stop model and vector service independently. Record degraded behavior and recovery. What if a worker crashes after indexing?|
|M6 Portfolio|3–5|Build release from clean checkout, sample demo, walkthrough video, architecture diagram, results and limitations.|A peer reproduces one run without secrets. Explain measured trade-offs in 90 seconds.|

M2 previews pairings only. M3 persists them. Finish the deterministic MVP before introducing model dependencies. Each pull request includes goal, small diff, tests, one failure example, run instructions and a short explanation in your own words.

## Evaluation protocol
1. Create 60 labelled route pairs across multiple synthetic projects. Include 20 matches, 20 differences and 20 unknown cases including aliases and missing context. Split by project into 15 development and 45 held-out examples. Freeze inputs and expected evidence spans before tuning.
2. Create 40 questions with answerable, ambiguous, conflicting and unanswerable examples, ten each. Use separate 8 development and 32 held-out questions. Label expected file or page spans and acceptable abstentions. Include identifiers and paraphrases.
3. Use a Java test harness with fixed model digests, prompt version, chunk policy and corpus hash. Compare BM25, vector and fusion on identical questions. Save ranked IDs, timings and outcome. Repeat generation three times and report variation. Never count duplicate runs as independent examples.
4. Report mismatch precision TP/(TP+FP), recall TP/(TP+FN), unknown rate and confusion matrix. Report evidence Recall@5 as average fraction of expected spans found per answerable query. Manually grade supported factual claims / all factual claims and correct abstentions / unanswerable questions. Report raw counts, failures and undefined denominators.
5. Proposed release targets are ≥90% mismatch precision, ≥80% mismatch recall, ≥80% evidence Recall@5, ≥90% supported claims and zero foreign citations. Also report answer coverage to expose excessive refusal. Block release on scope leaks. If hybrid adds latency without measurable retrieval gains, keep the simpler winner. Publish misses honestly.

## ₹0 release strategy
Use local MySQL, Qdrant and Ollama for the full backend demo. Ship a sample-only public walkthrough and a recorded real run if always-on hosting is unavailable. Label each mode explicitly. Evaluate a free Java host only after measuring RAM, persistence, model availability, sleep behavior and quotas. Do not enable billing or expose a personal machine. A static demo is evidence of UX only.

## Interview rehearsal · use after implementation
**Problem:** “Naye developer ko README aur code mein alag endpoints mile. Usse pata nahi tha kaunsi release ki instructions follow kare.”

**Design:** “Maine JavaParser se controller aur method mapping combine ki. Reviewer ne guide ka operation handler se link kiya. Java ne routes compare kiye. Spring AI ko sirf selected evidence diya taaki woh explanation aur correction draft kar sake.”

**Failure:** “Agar gateway path rewrite karta hai toh dono routes valid ho sakte hain. Isliye system difference dikhata hai aur final decision reviewer ka hai. Model down ho tab bhi comparison chalta hai.”

**Evidence:** Show both revisions, the review event and one failed example. Quote actual measured numbers only. Explain why Recall@5 measures retrieval and claim support measures generation. If asked about scale, measure queue age and index latency before proposing distributed workers.

## First session after sign-off
Run the Maven wrapper test suite, record the current profile and create a baseline report with actual results. Trace one existing PDF question from controller to citation. Write a failing test for the fictional path join before starting the extractor in M2. Keep deployment and unrelated refactors outside this first session.
