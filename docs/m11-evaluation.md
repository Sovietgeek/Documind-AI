# M11 · Form and eligibility reliability

## How the test works

The [new cases](../checks/fresh-cases.tsv) have 15 answerable questions, one ambiguous question and one absent fact. The key was written before running the previous backend. The new documents were excluded from the M9 and M10 suites. They come from one publisher, so this is a small English form benchmark. A single reviewer checked the returned text against the key. This is not a blind external audit.

The six source PDFs are [W-4R](https://www.irs.gov/pub/irs-pdf/fw4r.pdf), [W-4V](https://www.irs.gov/pub/irs-pdf/fw4v.pdf), [8863](https://www.irs.gov/pub/irs-pdf/f8863.pdf), [8880](https://www.irs.gov/pub/irs-pdf/f8880.pdf), [4506-T](https://www.irs.gov/pub/irs-pdf/f4506t.pdf) and [843](https://www.irs.gov/pub/irs-pdf/f843.pdf). The dates vary. [The download script](../checks/field-pdfs.ps1) verifies the exact PDF bytes. The benchmark checks document comprehension only.

A success requires the requested fact, necessary scope, correct document, accepted physical page and a quote present in the retrieved passage. A list number receives no credit for a percentage. An isolated condition that omits whether it qualifies or disqualifies someone is incomplete. Unanswered factual questions stay in the denominator. The two control cases are scored separately.

## Interview walkthrough

1. Hybrid search ranks passages. Some short form instructions can fall outside the top five.
2. [FormEvidence](../src/main/java/com/documind/knowledge/FormEvidence.java) recognizes supported requests such as a percentage, named unit, recipient or signature. It checks original passages across the bounded selection and uses retrieval rank as a tie-breaker. It checks line references separately from amounts. Eligibility bullets can include nearby context from the same passage.
3. [KnowledgeService](../src/main/java/com/documind/knowledge/KnowledgeService.java) promotes a selected passage to citation one, preserving the original document and page. A missing typed match triggers abstention. Close conflicting matches across documents request clarification. Other question types still use the existing policy and Spring AI paths.
4. The reported page rank is measured after this reranking. It does not measure raw embedding quality. Pattern matching cannot reliably resolve all exceptions, tables, multiple rates or layouts.

## Reproduction

Start the local accounts service on port 8081. The benchmark creates a local account and leaves test documents there. Store outputs from the two builds separately. Use this test harness for both. For the earlier application use commit a04eb42 and add `"-Dquality.before=true"` to the fresh Maven command. The flag only selects an output directory.

```powershell
./checks/field-pdfs.ps1
./mvnw.cmd -o "-Dquality.field=true" "-Dquality.fresh=true" "-Dtest=FieldBenchmarkTest" test
node checks/field-report.cjs --fresh --prepare
```

Read each returned claim against the PDF. Enter a boolean and note for each decision in `target/m11/after/fresh-review.json`. Run `node checks/field-report.cjs --fresh`. Add `--before` to both Node commands for baseline data. Reviews are linked to the digest of the raw responses. Archive previous reviews before starting another run.

For M10 regression suites replace `"-Dquality.fresh=true"` with `"-Dquality.m11=true" "-Dquality.holdout=true"` for W-9 or `"-Dquality.m11=true" "-Dquality.after=true"` for the multilingual set. Replace `--fresh` with `--m11 --holdout` or `--m11 --after` in both scoring commands.

## Measured results

| Correct answer with page evidence | M10 | M11 |
|---|---:|---:|
| New percentage questions | 5/5 | 5/5 |
| New eligibility questions | 3/5 | 5/5 |
| New form instructions | 2/5 | 5/5 |
| **Six new forms combined** | **10/15 (66.7%)** | **15/15 (100%)** |
| Previous W-9 English and Spanish | 4/10 (40%) | 8/10 (80%) |
| Previous multilingual policies | 19/22 (86.4%) | 21/22 (95.5%) |

[Per-question decisions](m11-results.md) and [earlier regression baselines](m10-results.md) include the expected pages and review notes. The fresh test already had a correct page at rank one for every factual question on M10. The gains came from extracting the right text and preserving the governing condition. Both builds had the same percentage score on the new PDFs. On W-9, English backup withholding improved. The Spanish percentage still produced no answer and the English recipient question picked a special case.

The six new forms were used during development. This measures improvements on a fixed test set. Independent validation across other publishers remains open. Some correct facts appear within long quotes, especially the eligibility chart. The review measures factual coverage and page support, without grading readability.

The first policy run scored 20/22. It lost a Spanish duration because the count check required an English unit. A follow-up added Spanish units and recovered the duration on rerun. The Spanish question about a second opinion in an English document still went unanswered. The other two suites were measured before that final change.
