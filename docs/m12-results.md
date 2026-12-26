# M12 · Company PDF holdout

The local M11 backend at 7e9897e scored **10/20 (50%)**. The 80% target required 16 correct responses. These documents were new to the project evaluation suites. Model pretraining exposure is unknown. No production code changed during evaluation.

| Primary task | Correct |
|---|---:|
| Insurance policy prose and endorsement | 4/5 |
| Repair contract | 3/4 |
| Financial narrative | 3/3 |
| Table lookup | 0/4 |
| Image-only uploads | 0/4 |

Seven source files, 20 answerable questions, one run and one reviewer. The two scanned files account for four questions. Both uploads returned HTTP 422. Five other PDFs indexed. Of 16 questions on indexed files, 12 received answers, four received insufficient evidence and 10 had a correct answer with a supporting physical page. Indexed accuracy was 62.5%. The upload failures remain in the overall score. One point requires the requested fact and scope. For tables the answer must identify the requested cell with its unit and applicable period. A quote containing two unassigned amounts fails.

The [question key](../checks/company-cases.tsv) and [PDF hashes](../checks/company-sources.tsv) were set before scoring. Labels stayed outside the API. Each request selected one document. Results describe these cases only. Multiple questions share files, and all finance prose comes from one release. After review these files are regression tests. Reserve new issuers for the next independent evaluation.

## Reproduce

With the local accounts backend on port 8081, run the following from the repository root. The test creates an isolated account. A green Maven result means the harness collected every outcome. Review the returned claims and cited pages in target/m12/answers.json against the key to assess accuracy.

```powershell
./checks/company-pdfs.ps1
./mvnw.cmd -o "-Dquality.company=true" "-Dtest=CompanyBenchmarkTest" test
```

## Individual decisions

| ID | PDF | Question | Expected page | Cited | Review |
|---|---|---|---:|---|---|
| 01 | [pet](https://www.directline.com/assets/pdf/pet-insurance-policy-document.pdf) | How many days before renewal will you write to me? | 6 | 6 | Pass, minimum notice |
| 02 | [pet](https://www.directline.com/assets/pdf/pet-insurance-policy-document.pdf) | How many weeks do you have to complete complaint investigations? | 5 | 5 | Pass, investigation window |
| 03 | [travel](https://www.directline.com/assets/pdf/travel-annual-ipid.pdf) | What is the maximum number of days per trip? | 2 | 2 | Pass, trip limit |
| 04 | [travel](https://www.directline.com/assets/pdf/travel-annual-ipid.pdf) | What accommodation is required for UK trips? | 2 | 2 | Pass, both conditions |
| 05 | [geico](https://partners.geico.com/lienholders/Forms/LossPayableClause/UE316T%2803-08%29.pdf) | At what time is this endorsement effective? | 1 | — | INSUFFICIENT_EVIDENCE |
| 06 | [apple](https://images.apple.com/legal/sales-support/terms/repair/docs/Retail_Repair_US_Terms_Conditions.pdf) | How long does Apple warrant the service from the date of service? | 1 | 1 | Pass, service period |
| 07 | [apple](https://images.apple.com/legal/sales-support/terms/repair/docs/Retail_Repair_US_Terms_Conditions.pdf) | Where must I return the product to claim under the warranty? | 1 | 1 | Pass, service location |
| 08 | [apple](https://images.apple.com/legal/sales-support/terms/repair/docs/Retail_Repair_US_Terms_Conditions.pdf) | Who pays the expense of returning the product for a warranty claim? | 1 | — | INSUFFICIENT_EVIDENCE |
| 09 | [apple](https://images.apple.com/legal/sales-support/terms/repair/docs/Retail_Repair_US_Terms_Conditions.pdf) | When can Apple consider an unpaid unclaimed product abandoned? | 2 | 2 | Pass, trigger and interval |
| 10 | [berk](https://www.berkshirehathaway.com/news/feb2225.pdf) | How much did Berkshire spend to repurchase shares during 2024? | 2 | 2 | Pass, amount and period |
| 11 | [berk](https://www.berkshirehathaway.com/news/feb2225.pdf) | What was insurance float at year end 2024? | 2 | 2 | Pass, amount and date |
| 12 | [berk](https://www.berkshirehathaway.com/news/feb2225.pdf) | What were the full year 2024 after-tax realized gains? | 1 | 1 | Pass, realized full-year figure |
| 13 | [berk](https://www.berkshirehathaway.com/news/feb2225.pdf) | What were full year 2024 net earnings attributable to Berkshire shareholders? | 1 | — | INSUFFICIENT_EVIDENCE |
| 14 | [berk](https://www.berkshirehathaway.com/news/feb2225.pdf) | What were operating earnings in the fourth quarter of 2023? | 2 | 1 | Fail, introductory text on wrong page |
| 15 | [berk](https://www.berkshirehathaway.com/news/feb2225.pdf) | What were BNSF earnings for full year 2024? | 2 | — | INSUFFICIENT_EVIDENCE |
| 16 | [pet](https://www.directline.com/assets/pdf/pet-insurance-policy-document.pdf) | What is the Advanced vet fee limit per condition? | 3 | 3 | Fail, both amounts listed without selecting the Advanced limit |
| 17 | [contract](https://assets.publishing.service.gov.uk/media/5a805b4de5274a2e87db959a/foi-2015-20466-mckinsey-contract.pdf) | When did the contract take effect? | 1 | — | /api/v1/documents HTTP 422 |
| 18 | [contract](https://assets.publishing.service.gov.uk/media/5a805b4de5274a2e87db959a/foi-2015-20466-mckinsey-contract.pdf) | What is the contract value excluding VAT? | 1 | — | /api/v1/documents HTTP 422 |
| 19 | [scan](https://find-and-update.company-information.service.gov.uk/company/09404821/filing-history/QTRBOEU4SE1hZGlxemtjeA/document?download=0&format=pdf) | What is the circulation date of the written resolution? | 1 | — | /api/v1/documents HTTP 422 |
| 20 | [scan](https://find-and-update.company-information.service.gov.uk/company/09404821/filing-history/QTRBOEU4SE1hZGlxemtjeA/document?download=0&format=pdf) | What is the maximum aggregate nominal amount directors can allot? | 1 | — | /api/v1/documents HTTP 422 |

Raw response SHA-256 `e3c0d8fb2754f4fce74192c9418af2afdd8a0a3142a5442b6de8da9d0cf69804`
