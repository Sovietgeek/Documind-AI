# M13 and M14 · Document reliability

| Evaluation | Earlier | Final |
|---|---:|---:|
| [M12 company regression](m12-results.md) | 10/20 | 17/20 (85%) |
| HP, Coca-Cola and AA development set | 6/10 | 9/10 (90%) |
| Sony and Target held out until the last build | untested | 6/10 (60%) |

The 80% goal remains open on unseen documents. These are single runs on small, manually reviewed English datasets. The second set became development data after its first run. The final holdout had four contract questions, four finance questions and two table lookups. It included no scans. Model training exposure is unknown. Keep future validation documents separate from all three sets.

## Engineering walkthrough

1. PDFBox reads native text. On blank pages in the Docker build, PageOcr renders grayscale images up to 2200 pixels on the longest edge and invokes English Tesseract locally. Each child has a 20 second timeout. The synchronized worker bounds memory but long uploads can queue. The full M12 run took about six minutes. Outside Docker install Tesseract with English data and set DOCUMIND_OCR=true. Existing files require reprocessing.
2. TableCells runs on a spatially sorted copy for selected layouts. It adds labelled cells to the original page text. These are normalized representations, not verbatim quotes. Supported layouts include quarter/year pairs, comparative statements and selected insurance schedules. Arbitrary layouts and multi-cell calculations remain unsupported.
3. StructuredEvidence matches the requested row and period, with additional rules for explicit dates, definitions and amounts. Conflicting candidates can request clarification. Other questions follow the existing retrieval pipeline. Some field rules were developed using M12 failures.
4. Review requires the expected fact, scope and exact physical page. The checker verifies that every credited claim occurs in a cited passage from a selected document. A reviewer checks meaning against the PDF. A correct date on an unlisted duplicate page still fails.

## Reproduce

Use a running accounts backend on localhost port 8081 with the new Docker image. Run each suite from the repository root. Archive previous results before repeating. PDF links and SHA-256 hashes are stored in the corresponding source TSV files.

```powershell
./checks/company-pdfs.ps1
./checks/company-pdfs.ps1 -Independent
./checks/company-pdfs.ps1 -Blind
foreach ($suite in 'company','independent','blind') {
    ./mvnw.cmd -o "-Dquality.company=true" "-Dquality.$suite=true" "-Dtest=CompanyBenchmarkTest" test
    $dir = if ($suite -eq 'company') {'m12'} else {'m14'}
    $file = "target/$dir/$suite-answers.json"
    node checks/company-review.cjs $suite $file
}
```

Inspect each PDF and fill null entries in each generated review with true or false. With the corresponding suite and file variables, run `node checks/company-review.cjs $suite $file "$file.review.json"`. A response digest prevents reuse of a review on a changed run.

## [company](../checks/company-cases.tsv) · [PDF sources](../checks/company-sources.tsv)

| ID | File | Expected page | Cited | Review |
|---|---|---|---|---|
| 01 | pet | 6 | 6 | Pass |
| 02 | pet | 5 | 5 | Pass |
| 03 | travel | 2 | 2 | Pass |
| 04 | travel | 2 | 2 | Pass |
| 05 | geico | 1 | 1 | Pass |
| 06 | apple | 1 | 1 | Pass |
| 07 | apple | 1 | 1 | Pass |
| 08 | apple | 1 | 1 | Pass |
| 09 | apple | 2 | 2 | Pass |
| 10 | berk | 2 | 2 | Pass |
| 11 | berk | 2 | — | Abstained on insurance float, previously correct |
| 12 | berk | 1 | 1 | Pass |
| 13 | berk | 1 | 1 | Pass |
| 14 | berk | 2 | 2 | Pass |
| 15 | berk | 2 | 2 | Pass |
| 16 | pet | 3 | 3 | Pass |
| 17 | contract | 1 | 18 | Correct date on page 18, key requires page 1 |
| 18 | contract | 1 | — | Requested clarification on value |
| 19 | scan | 1 | 1 | Pass |
| 20 | scan | 1 | 1 | Pass |

Response digest `ed336f254db14bbaf321546972f4c35cd053f40648bc433d7c33a4f0dfa3d376`

## [independent](../checks/independent-cases.tsv) · [PDF sources](../checks/independent-sources.tsv)

| ID | File | Expected page | Cited | Review |
|---|---|---|---|---|
| 01 | hp | 2 | 2 | Pass |
| 02 | hp | 2 | 2 | Pass |
| 03 | hp | 5 | 5 | Pass |
| 04 | hp | 1 | 1 | Pass |
| 05 | coke | 1,2 | 1 | Pass |
| 06 | coke | 2 | 2 | Pass |
| 07 | coke | 10 | 10 | Pass |
| 08 | aa | 17 | 17 | Pass |
| 09 | aa | 17 | 17 | Pass |
| 10 | aa | 12 | — | Requested clarification on fire excess |

Response digest `bf60c341119785fdaba6bb136e548af9034560beba34f52e9ed00f25eb437864`

## [blind](../checks/blind-cases.tsv) · [PDF sources](../checks/blind-sources.tsv)

| ID | File | Expected page | Cited | Review |
|---|---|---|---|---|
| 01 | sony | 1 | 2 | Confused registration with purchase deadline |
| 02 | sony | 2 | 2 | Pass |
| 03 | sony | 2 | 2 | Pass |
| 04 | sony | 4 | 4 | Pass |
| 05 | target | 3 | 1 | Growth rate instead of net sales |
| 06 | target | 4 | 4 | Pass |
| 07 | target | 4 | 4 | Pass |
| 08 | target | 3 | 3 | Pass |
| 09 | target | 6 | 9 | Rate table instead of cost of sales |
| 10 | target | 6 | 9 | Rate table instead of expenses |

Response digest `2163cb75517115e76c1482717b52de9f6c748d1680fbee981752cf53b4f75706`
