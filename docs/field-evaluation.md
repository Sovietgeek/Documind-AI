# M9 · Public PDF evaluation

[Open the case results](field-results.md) and [the frozen answer key](../checks/field-cases.tsv). This run uses the M8 backend without changes to retrieval, prompts, validation or model configuration. Unseen means new to the project's M7/M8 fixture suite. The model's pretraining data is unknown.

## Source editions

| ID | Original publisher PDF | Use |
|---|---|---|
| 0 | [U.S. Department of Labor employee guide](https://www.dol.gov/sites/dolgov/files/WHD/legacy/files/employeeguide.pdf) | Long English policy, eligibility, deadlines, exceptions and return to work |
| fmlasp | [Spanish FMLA poster](https://www.dol.gov/sites/dolgov/files/WHD/legacy/files/fmlasp.pdf) | Spanish and cross-language questions |
| minwagesp | [Spanish wage poster](https://www.dol.gov/sites/dolgov/files/WHD/legacy/files/minwagesp.pdf) | Spanish, ambiguous pay categories |
| 3 | [English wage poster](https://www.dol.gov/sites/dolgov/files/WHD/legacy/files/minwagep.pdf) | Hindi query over English text and absent fact |
| hindi | [New York Department of Labor bilingual handout](https://dol.ny.gov/system/files/documents/2026/02/p750e-s-12-25_en-hi.pdf) | English on page 1, Hindi on page 2 |

These files are test inputs. The benchmark checks what each edition says. It does not assess current legal requirements.

## Protocol

1. Read the original documents and freeze the physical page numbers, question types and expected facts before sending any prompts. Each request starts an independent conversation scoped to one file.
2. The Java client signs into a new local test account, indexes the original files through the synchronous upload route and sends only the question and document ID. Raw answers remain local. The account and indexed documents persist on the local server.
3. Count the earliest top-five hit on an accepted physical page. This measures page selection only. The expected Hindi page is 2. A one-page poster can score a hit even for an unrelated passage.
4. For every ANSWERED response, check whether the visible quotes supply the requested fact, correct subject and necessary conditions. A quote without the requested value fails even if the right page was retrieved. The scorer separately verifies the document ID, page and verbatim text in the cited passage. A correct answer with a valid citation requires both checks.
5. Ambiguous questions have multiple plausible interpretations. An abstention avoids guessing but does not earn clarification credit. Absent questions have no document answer. Report abstentions separately from correct factual answers. This test does not measure contradiction detection.

## Reproduce locally

Start the accounts server on port 8081 with the local models available. Run from the repository root with Maven dependencies cached.

```powershell
./checks/field-pdfs.ps1
./mvnw.cmd -o "-Dquality.field=true" "-Dtest=FieldBenchmarkTest,QualityReportTest" test
node checks/field-report.cjs --prepare
```

Review the printed claims against the key and source pages. Fill in each boolean and brief reason in `target/m9/review.json`, then run `node checks/field-report.cjs`. The report is written to `target/m9/report.md`. Archive any existing review file before preparing a new one. The scorer rejects reviews linked to a different raw response digest. The download script checks file digests because publishers may replace a PDF at the same URL.

The sample is small, concentrated in employment policies and graded by one reviewer. It provides a diagnostic snapshot. A reliable production estimate would require more domains, multiple reviewers, paraphrase variants and repeated runs.
