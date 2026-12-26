# M10 · Evaluating answers on public documents

## Results

| Set | Correct with citation before | Correct with citation after | Answered before → after | Top page hit before → after |
|---|---:|---:|---:|---:|
| M9 regression | 2/22 (9.1%) | 19/22 (86.4%) | 4 → 21 | 22 → 22 |
| New W-9 editions | 0/10 (0%) | 4/10 (40%) | 0 → 6 | 6 → 7 |

[Full per-question review](m10-results.md) · [M9 baseline](field-results.md)

The regression target was met. The new-document target was missed by four correct answers. Both sets prompted clarification for all five deliberately ambiguous requests combined. All five absent facts produced abstentions. These are small, targeted sets. The new documents are translations of the same form and do not establish broad generalization.

The two wrong policy responses applied a special employee rule to a general question and returned a key-employee definition for a headcount threshold. One cross-language question went unanswered. Both W-9 percentage answers quoted a list marker without the requested percentage. Recipient and hotline questions went unanswered in both languages. A valid page alone is insufficient. Next priorities are matching eligibility scope, requiring the requested unit in the returned text and retrieving short instructions in form headers.

An initial development run exposed a database follow-up regression and flattened flowchart branches. After corrections the final runs used the same application build. The scores above refer to the final runs. The new documents were unseen by the M9 fixture suite. They are now regression material and should not be reused as a fresh holdout for further tuning.

## Test design

The [M9 questions](../checks/field-cases.tsv) and [previous scores](field-results.md) were kept fixed. Their failures informed the changes, so this is a regression set. The separate [new cases](../checks/holdout-cases.tsv) cover two language editions of a single form from the IRS, [English W-9](https://www.irs.gov/pub/irs-pdf/fw9.pdf) and [Spanish W-9](https://www.irs.gov/pub/irs-pdf/fw9sp.pdf). Their questions and accepted pages were written before testing and were excluded from the M9 fixture suite. These are document comprehension tests only.

The first run on new files used the previous accounts backend. The new backend indexed fresh copies and received the same questions in separate threads. The 80% target means at least 18 of 22 answers on M9 and 8 of 10 on the separate set. Clarifications and missing facts have separate denominators. One reviewer checked whether the returned evidence answered the actual question. A matching page with a missing answer receives zero credit.

## Code walkthrough

1. PDFBox follows the producer's content order. Wrapped lines are joined within each physical page. This reduces broken sentences and mixed columns for the tested handouts. PDFs with unordered content streams or scans may still fail. Existing indexed chunks do not change automatically.
2. [HybridSearch](../src/main/java/com/documind/knowledge/HybridSearch.java) preserves combining marks in words. [PolicyEvidence](../src/main/java/com/documind/knowledge/PolicyEvidence.java) uses a small English, Spanish and Hindi vocabulary and checks for requested quantities and units. It scores complete sentences from the retrieved passages. The UI displays the source language with original page references. This is limited cross-language matching, not general translation.
3. A high-scoring sentence can be returned directly. Other cases use the existing Spring AI selection path. A score is a heuristic and cannot guarantee that the sentence answers the question. Short, underspecified questions can trigger a localized clarification without a citation.
4. [FieldBenchmarkTest](../src/test/java/com/documind/knowledge/FieldBenchmarkTest.java) sends only the PDF IDs and question. [The offline scorer](../checks/field-report.cjs) checks file, page and quoted text plus the reviewer's verdict. Scoring does not use the application model.

## Reproduce

Run from the project root with the accounts backend on port 8081. The test creates a new local account and leaves its indexed documents and history there. Archive earlier outputs before re-running. The downloader checks file hashes.

```powershell
./checks/field-pdfs.ps1
./mvnw.cmd -o "-Dquality.field=true" "-Dquality.after=true" "-Dtest=FieldBenchmarkTest" test
./mvnw.cmd -o "-Dquality.field=true" "-Dquality.holdout=true" "-Dtest=FieldBenchmarkTest" test
node checks/field-report.cjs --after --prepare
node checks/field-report.cjs --holdout --prepare
```

Review the printed answers against the PDFs. Enter the correctness decision and a short note in each review JSON under `target/m10/after`. Repeat the two Node commands without `--prepare` to score. For the earlier backend run, use the holdout Maven command with `"-Dquality.before=true"` and add `--before` to both holdout scoring commands. That flag selects the output directory only. It does not switch the running backend.
