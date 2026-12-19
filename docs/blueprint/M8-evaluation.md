# M8.3 | Atlas benchmark

[Open the interactive report](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/evaluation.html)

The Java app serves three fixed runs through `GET /api/v1/evaluations` after sign-in. The public report contains a saved copy of the same synthetic results. Neither view reads the user's projects. M8.3 is a fresh measurement on the M8.2 accounts build using the same Atlas v1 snapshot, sample PDFs and questions used for M4 and M5.

| Run | Exact answers | Cited excerpts | p50 | p95 |
|---|---:|---:|---:|---:|
| M4 | 6/10 | 13 | 541 ms | 923 ms |
| M5 | 8/10 | 15 | 543 ms | 870 ms |
| M8.3 | 7/10 | 14 | 614 ms | 914 ms |

## What the scores mean

- The ten answerable prompts have one reference sentence each in `checks/atlas-references.json`. Only an ANSWERED response with exactly one matching quote counts. This stricter metric can reject a useful paraphrase.
- The runner checks each cited excerpt is contained in the cited source before saving a case. The count describes checked spans, not accuracy. The stored fixtures omit full passages and database identifiers.
- Each of the ten conflicting prompts expects two locations. In M8.3, BM25 and vector retrieval each averaged 95% Recall@5. Reciprocal rank fusion reached 100%. All ten received warnings. Nine of the other thirty prompts also triggered a warning, including five absent prompts. Inspect those cases before judging warning precision.
- All ten absent questions received insufficient-evidence responses. The unsupported-response metric counts other outcomes for those prompts only. It cannot estimate hallucinations in unrestricted generation. Ambiguous and absent prompts have no labelled retrieval locations.
- Timings are sequential browser API round trips after warm-up. Percentiles use nearest rank. The repeated corpus, small groups and local machine conditions limit comparisons. One missed vector metadata answer explains the difference from M5. Its expected page was retrieved. This alone does not establish why the answer stage declined.

## Reproduce

Start the accounts stack, install Playwright Chromium and run the following from the repository root.

~~~sh
node checks/knowledge.cjs --benchmark
node checks/atlas-report.cjs
node checks/evaluation.cjs
~~~

The first command creates a synthetic account, imports Atlas, asks one warm-up question and measures 40 prompts. It writes `target/atlas-evaluation.json`. The second checks the question order, labels and rank ranges and creates `target/atlas-report.json`. Neither command overwrites committed fixtures. The third checks the running dashboard and writes its synthetic response to `target/atlas-public.json`. It tests the deployed fixtures, not the new candidate run.

For another baseline, review all candidate cases, add a separate versioned fixture under `src/main/resources/benchmark`, register it in `EvaluationController` and extend tests. Do not silently replace older results. The historic M4 and M5 reports remain available in this directory.

![Saved Atlas results in the local accounts application](M8-evaluation.png)
