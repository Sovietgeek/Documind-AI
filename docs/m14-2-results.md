# M14.2 · Sentence ranking and financial evidence

| Evaluation | M14 | M14.2 |
|---|---:|---:|
| Aviva policy, held out | 5/5 | 5/5 |
| Walmart release, held out | 1/5 | 1/5 |
| **Combined held-out documents** | **60%** | **60%** |
| PepsiCo, layout inspected during development | 2/5 | 5/5 |
| Sony and Target, previous regression set | 6/10 | 9/10 |

The 80% unseen target was missed. The gains were concentrated in supported financial layouts. Walmart missed adjusted EPS, debt, the free cash flow decrease and segment sales. The new response to the decrease question cited an explanation on page 15 instead of the amount on page 2. This is a regression from abstention to an incorrect answer. Sony registration now produces an abstention instead of a purchase deadline. The two held-out PDFs are a small sample and do not validate reliability for arbitrary reports.

M14 (b9f7b04) and M14.2 ran through the local HTTP API with isolated accounts. Each question selected one PDF. A pass requires a complete answer with the expected scope, a quote present in the selected document's indexed passage and the accepted physical page. Table cells are normalized extractions. The reviewer checked their values against the rendered rows. Incorrect answers, clarifications and missing answers receive zero credit.

## Evaluation boundaries

- [Aviva and PepsiCo](../checks/transfer-sources.tsv) were absent from previous project suites. The developer inspected the documents and wrote the key. The table implementation used PepsiCo's layout, so this is an internal evaluation with new sources. It does not establish performance on arbitrary unseen layouts. Aviva replaced a John Lewis URL that served HTML. The revised harness checks the PDF signature. Both builds ran on the same replacement files. [Questions](../checks/transfer-cases.tsv)
- [Sony and Target](../checks/blind-sources.tsv) were previously evaluated in M14. They are now regression cases. [Questions](../checks/blind-cases.tsv)
- One reviewer graded each run. Model training data is unknown. Results include the whole pipeline and cannot attribute gains to any single component.

## Interview walkthrough

1. Keep hybrid passage retrieval. Filter candidate sentences by intent and requested evidence, including dates and unit requirements.
2. When vector retrieval is available and more than one candidate remains, embed up to eight sentences in a batch. Add five times the query-to-sentence cosine similarity to each existing score, retaining the original citation. Use lexical ordering if the bounded model call fails. Direct structured answers bypass this step.
3. [PeriodTable](../src/main/java/com/documind/service/PeriodTable.java) recognizes two reporting groups, each with two dates. Check for matching date pairs and a scale in millions. Skip change columns and reject incomplete rows. This is a parser for selected layouts, with no general arithmetic engine.
4. [EvidenceVerifier](../src/main/java/com/documind/knowledge/EvidenceVerifier.java) also checks model and fallback claims. Its rules reduce specific errors but do not prove logical entailment.

## Reproduction

Use the M14 Docker image on localhost port 18842 and the current accounts image on 8081. Use fresh workspaces and archive earlier response and review files first.

```powershell
./checks/company-pdfs.ps1 -Transfer
./mvnw.cmd -o "-Dquality.company=true" "-Dquality.transfer=true" "-Dquality.baseline=true" "-Dtest=CompanyBenchmarkTest" test
./mvnw.cmd -o "-Dquality.company=true" "-Dquality.transfer=true" "-Dtest=CompanyBenchmarkTest" test
node checks/company-review.cjs transfer target/m14/transfer-answers.json
```

Review the printed claims against the key, fill the null decisions and repeat the Node command with the review file as the third argument. Use transfer-before.json for the baseline. See [the M14 protocol](m14-results.md) for the old Sony and Target set.

For [Walmart](../checks/holdback-sources.tsv) use -Holdback and quality.holdback in place of the transfer flags. The [five questions](../checks/holdback-cases.tsv) were written after the production build was frozen. No production changes followed. Aviva also entered after the freeze. Neither PDF contributed to implementation. The PepsiCo layout informed development. Count Sony and Target separately because they were evaluated in M14.

## Case audit

The last two columns show physical pages. A dash denotes no claim. An incorrect page cannot pass.

### transfer

| Case | File | Before | After | Before page | After page |
|---|---|---|---|---|---|
| 01 | aviva | Pass | Pass | 1 | 1 |
| 02 | aviva | Pass | Pass | 9 | 9 |
| 03 | aviva | Pass | Pass | 12 | 12 |
| 04 | aviva | Pass | Pass | 31 | 31 |
| 05 | aviva | Pass | Pass | 36 | 36 |
| 06 | pepsi | Pass | Pass | 7 | 7 |
| 07 | pepsi | Pass | Pass | 7 | 7 |
| 08 | pepsi | Miss | Pass | 1 | 8 |
| 09 | pepsi | Miss | Pass | — | 8 |
| 10 | pepsi | Miss | Pass | — | 8 |

Before SHA-256 `a8bfe397948fb1043da67f3baca97aa2b79ab0d52de28f2d242f78b64939f503`

After SHA-256 `27835ed0ae174fb4069675cd6e8583c224a26242af75ef52d9b685ce2f1f3d55`

### holdback

| Case | File | Before | After | Before page | After page |
|---|---|---|---|---|---|
| 01 | walmart | Miss | Miss | — | — |
| 02 | walmart | Miss | Miss | — | — |
| 03 | walmart | Pass | Pass | 2 | 2 |
| 04 | walmart | Miss | Miss | — | 15 |
| 05 | walmart | Miss | Miss | — | — |

Before SHA-256 `91c3a222bed0337feeb4bd7b6da841e0ed2b96886a35712c9acb496b1d9a8afc`

After SHA-256 `b7d3a7e2c66e96e905d14d3a37e9905aa808fd14841a2f0109d17254d603b148`

### blind

| Case | File | Before | After | Before page | After page |
|---|---|---|---|---|---|
| 01 | sony | Miss | Miss | 2 | — |
| 02 | sony | Pass | Pass | 2 | 2 |
| 03 | sony | Pass | Pass | 2 | 2 |
| 04 | sony | Pass | Pass | 4 | 4 |
| 05 | target | Miss | Pass | 1 | 3 |
| 06 | target | Pass | Pass | 4 | 4 |
| 07 | target | Pass | Pass | 4 | 4 |
| 08 | target | Pass | Pass | 3 | 3 |
| 09 | target | Miss | Pass | 9 | 6 |
| 10 | target | Miss | Pass | 9 | 6 |

Before SHA-256 `2163cb75517115e76c1482717b52de9f6c748d1680fbee981752cf53b4f75706`

After SHA-256 `35c867f29ba4fdfb100e99a975bba386a044a8d2709a8a1be53d376a6a5db44b`
