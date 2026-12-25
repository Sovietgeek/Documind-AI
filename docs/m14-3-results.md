# M14.3 · Spatial table extraction and arithmetic

| Documents | M14.2 | First M14.3 run | Final M14.3 |
|---|---|---|---|
| Driven Brands and TD SYNNEX (held out) | 1/10 (10.0%) | 8/10 (80.0%) | 8/10 (80.0%) |
| Amazon and DoorDash | 2/12 (16.7%) | 3/12 (25.0%) | 10/12 (83.3%) |
| Freshworks and Ubiquiti | 3/10 (30.0%) | 3/10 (30.0%) | 8/10 (80.0%) |

The final holdout improved from 1/10 to 8/10. Direct table lookups scored 4/4, arithmetic 3/4 and narrative 1/2. The average question received a clarification. The total revenue question returned a regional amount. The first evaluation of each new pair scored 3/12, 3/10 and 8/10 respectively, across successive builds. These should not be pooled as a single frozen-model result. On the development sets the final build missed AWS sales, a depreciation sum, the dividend payment date and quarterly revenue. The depreciation sum had passed on the first iteration.

## Reading the numbers

The M14.2 backend (1cb9100) and the new build ran locally on the same PDF bytes, via separate authenticated sessions. One reviewer checked the requested metric, units, dates and physical page. An operand list alone does not answer an arithmetic question. Each calculation must have the right result, direction and supporting values. The Node checker binds review decisions to a response digest and checks passage containment, document identity and page. Semantic and arithmetic checks require human review.

The Amazon and DoorDash run exposed problems with right-aligned cells. Freshworks exposed a gap between column headings and data. These two suites became development sets. The column spacing and section heading fixes were frozen before choosing Driven Brands and TD SYNNEX. This last pair is the final holdout. It has four lookups, four calculations and two narrative questions. Earlier runs are included to avoid hiding selection effects. The small samples come from English financial reports. No inference about all PDF types or model pretraining follows.

## Data path

1. [SpatialRows](../src/main/java/com/documind/service/SpatialRows.java) groups PDFBox glyphs by page coordinates, reconstructs words and tests numeric cells against distinct headers. A normalized row is added to the indexed text on the same page. Existing layouts still have their earlier fallback extractors.
2. [GridAnswer](../src/main/java/com/documind/knowledge/GridAnswer.java) matches the row label and explicitly named columns. BigDecimal handles arithmetic for two values. Percentage change uses the first named period as the base, requires a positive denominator and rounds to two decimals. A derived result stays separate from its evidence.
3. [Workspace](../prototype/src/Workspace.jsx) shows the calculation above the source row. The row is reconstructed text, so a PDF text search may not highlight it verbatim. Upload a new version to index existing files with the new extractor.
4. The parser does not infer merged parent headers, currency conversion, or mixed-unit calculations. OCR-only pages lack native text coordinates. Unsupported layouts can still return an incomplete or incorrect excerpt. Verify source pages for consequential use.

## Reproduce

Run the old accounts service on localhost port 18842 and the current one on 8081 with the same models. Archive previous answer and review files before repeating. Replace reserve with spatial or unseen for the development sets.

```powershell
./checks/company-pdfs.ps1 -Reserve
./mvnw.cmd -o "-Dquality.company=true" "-Dquality.reserve=true" "-Dquality.baseline=true" "-Dtest=CompanyBenchmarkTest" test
./mvnw.cmd -o "-Dquality.company=true" "-Dquality.reserve=true" "-Dtest=CompanyBenchmarkTest" test
node checks/company-review.cjs reserve target/m14/reserve-answers.json
```

Inspect every eligible response, enter decisions in the generated review file, then repeat the Node command with the review JSON as its third argument. Use reserve-before.json for the baseline. Maven success confirms completion, not accuracy.

## Driven Brands and TD SYNNEX (held out)

[PDF sources and hashes](../checks/reserve-sources.tsv) · [Question key](../checks/reserve-cases.tsv)

| ID | Type | Expected page | Old page | Final page | Final result |
|---|---|---|---|---|---|
| 01 | Narrative | 1 | 1 | 1 | Pass · ANSWERED |
| 02 | Lookup | 7 | — | 7 | Pass · Inventory · 2024 = 67527 thousand |
| 03 | Lookup | 7 | — | 7 | Pass · Restricted cash · 2023 = 657 thousand |
| 04 | Math | 7 | — | 7 | Pass · Total current assets · 2023 → 2024 · Difference = 163669 thousand |
| 05 | Math | 7 | — | — | Miss · CLARIFICATION_REQUIRED |
| 06 | Narrative | 1 | 2 | 2 | Miss · ANSWERED |
| 07 | Lookup | 9 | — | 9 | Pass · Goodwill · 2024 = 3895077 thousand |
| 08 | Lookup | 9 | — | 9 | Pass · Other current assets · 2023 = 642238 thousand |
| 09 | Math | 9 | 19 | 9 | Pass · Inventories · 2023 → 2024 · Change = 15.96% |
| 10 | Math | 9 | — | 9 | Pass · Property and equipment, net · 2023 → 2024 · Difference = 7000 thousand |

Baseline digest `b4a8dc2fc6f1383c6b3d83b5a93fc3c99a0506b0ff01bacfe49ea6d16f47e43e`

Final digest `385710694406385add881b67deb42b582d2c9b6ad2138156cad3ab9e7ae4d9f4`

## Amazon and DoorDash

[PDF sources and hashes](../checks/spatial-sources.tsv) · [Question key](../checks/spatial-cases.tsv)

| ID | Type | Expected page | Old page | Final page | Final result |
|---|---|---|---|---|---|
| 01 | Narrative | 1 | 1 | 1 | Pass · ANSWERED |
| 02 | Narrative | 1 | — | — | Miss · INSUFFICIENT_EVIDENCE |
| 03 | Lookup | 9 | — | 9 | Pass · Inventories · 2024 = 34214 million |
| 04 | Lookup | 9 | — | 9 | Pass · Total current assets · 2023 = 172351 million |
| 05 | Math | 9 | — | 9 | Pass · Goodwill · 2023 → 2024 · Difference = 285 million |
| 06 | Math | 9 | 1 | 9 | Pass · Marketable securities · 2023 → 2024 · Change = 67.42% |
| 07 | Narrative | 1 | 1 | 1 | Pass · ANSWERED |
| 08 | Lookup | 7 | — | 7 | Pass · Restricted cash · 2024 = 190 million |
| 09 | Lookup | 7 | — | 7 | Pass · Funds held at payment processors · 2023 = 356 million |
| 10 | Math | 7 | — | 7 | Pass · Total current assets · 2023 → 2024 · Average = 6491.5 million |
| 11 | Math | 7 | — | 7 | Pass · Accounts payable · 2023 → 2024 · Difference = 105 million |
| 12 | Math | 9 | 3 | — | Miss · INSUFFICIENT_EVIDENCE |

Baseline digest `918f91cd0a8b1d46b0ec4bf5c6526994b039d1eb92163882a6dd5b9b0842e6fb`

Final digest `d6592360c162e46c91884469748088d576929b01c3afb45972d207e21bd8c515`

## Freshworks and Ubiquiti

[PDF sources and hashes](../checks/unseen-sources.tsv) · [Question key](../checks/unseen-cases.tsv)

| ID | Type | Expected page | Old page | Final page | Final result |
|---|---|---|---|---|---|
| 01 | Lookup | 9 | 1 | 9 | Pass · Marketable securities · 2024 = 449750 thousand |
| 02 | Lookup | 9 | 9 | 9 | Pass · Total assets · 2023 = 1456772 thousand |
| 03 | Math | 9 | — | 9 | Pass · Accounts payable · 2023 → 2024 · Difference = 1866 thousand |
| 04 | Math | 9 | — | 9 | Pass · Deferred revenue · 2023 → 2024 · Average = 294917 thousand |
| 05 | Math | 9 | 2 | 9 | Pass · Goodwill · 2023 → 2024 · Change = 2278.48% |
| 06 | Narrative | 2 | 2 | 2 | Pass · ANSWERED |
| 07 | Narrative | 2 | — | — | Miss · INSUFFICIENT_EVIDENCE |
| 08 | Narrative | 1,2 | 1 | 1 | Miss · ANSWERED |
| 09 | Narrative | 5 | 5 | 5 | Pass · ANSWERED |
| 10 | Narrative | 2 | 2 | 2 | Pass · ANSWERED |

Baseline digest `dd823c62d644ab2abce18659f909e2a9bc1051c653c7178d7586819492ed2ab2`

Final digest `b089947aeb2d435346ad8889e276bd8a6641ddf3e4fb7f709290c30c156da6b2`
