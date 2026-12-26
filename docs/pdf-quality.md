# Measuring PDF answer quality

[Open the recorded benchmark](pdf-quality-baseline.md) or run the Java tests against the accounts server on localhost port 8081. The server must have indexing and its local models running. The benchmark uses real HTTP requests, creates a synthetic local account and leaves two generated PDFs and their saved questions in that account. It uses the synchronous document endpoint so the benchmark starts after indexing. It does not measure queue latency.

```powershell
./mvnw.cmd -o "-Dquality.live=true" "-Dtest=QualityBenchmarkTest,QualityReportTest" test
```

Read `target/quality-report.md`. Each successful run replaces the local report and `target/quality-run.json`. To rescore the last run without model calls, use the same fixture revision and run

```powershell
./mvnw.cmd -o "-Dquality.replay=true" "-Dtest=QualityBenchmarkTest,QualityReportTest" test
```

## How to explain the scores

[QualityBenchmarkTest](../src/test/java/com/documind/knowledge/QualityBenchmarkTest.java) defines one gold sentence per page. PDF B reverses the topic order. The dataset has 12 answerable questions, six missing facts and 12 comparison topics. [QualityReport](../src/test/java/com/documind/knowledge/QualityReport.java) scores returned responses without asking the model to grade itself.

- **Retrieval** measures how often the gold page occurs in the top one or three passages. Each case has a single relevant page. MRR@5 averages 1/rank across all answerable questions with zero credit for misses.
- **Citation accuracy** counts correct claim references divided by all references on answered prompts. The checker follows the one-based hit index and checks file, physical page and quoted text against the fixture.
- **Unsupported answer rate** counts answered prompts with any non-gold claim divided by answered prompts. This is a strict proxy for hallucination in an extractive system. It can flag an irrelevant quote or an equivalent paraphrase. It cannot establish a general hallucination rate. Always report how many questions were answered correctly and how many absent facts received an answer. Search-only outcomes signal model availability problems.
- **Contradiction accuracy** counts correct decisions on correctly paired evidence divided by all 12 pairs. Reviews and missing evidence receive zero credit. Precision measures how many aligned positive predictions were right. Recall measures how many of all labelled conflicts were found.

## What the first run exposed

Six questions had the correct page at rank one but received no verified answer. Inspect answer selection and validation separately from retrieval. The short pets clause was absent from returned hits. The detector missed the rephrased notice period and a storage amount in GB. Preserve these cases when testing fixes. Use a separate, larger holdout set before drawing production conclusions.
