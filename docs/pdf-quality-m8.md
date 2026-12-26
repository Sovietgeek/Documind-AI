# PDF quality · M7 and M8

The same 12 answerable prompts, 6 absent facts and 12 comparisons ran against the local accounts backend. The [M7 report](pdf-quality-baseline.md) is the original baseline. M8 used newly indexed PDFs with the original fixtures, labels and scorer. See [how to reproduce the run](pdf-quality.md).

| Metric | M7 | M8 |
|---|---:|---:|
| Retrieval hit rate @1 | 91.7% (11/12) | 100.0% (12/12) |
| Retrieval hit rate @3 | 91.7% (11/12) | 100.0% (12/12) |
| Mean reciprocal rank @5 | 0.917 | 1.000 |
| Citation accuracy | 100.0% (5/5) | 100.0% (12/12) |
| Unsupported answer rate (hallucination proxy) | 0.0% (0/5) | 0.0% (0/12) |
| Correct answers on answerable prompts | 41.7% (5/12) | 100.0% (12/12) |
| False answers on absent facts | 0.0% (0/6) | 0.0% (0/6) |
| Contradiction accuracy including unresolved cases | 75.0% (9/12) | 100.0% (12/12) |
| Conflict precision | 100.0% (4/4) | 100.0% (6/6) |
| Conflict recall | 66.7% (4/6) | 100.0% (6/6) |

## How to interpret the change

- Short standalone facts can survive the length filter. Existing indexed PDFs retain their previous chunks until processed again.
- After model abstention, a unique verbatim sentence can answer a supported question type when the subject and required evidence match. Multiple distinct candidates still require review.
- Storage units and alternative phrasings of employee duration requirements are normalized before comparison. Treating a general notice period as applying to employees is an assumption. Verify the surrounding policy and exceptions.
- These cases guided development. The results measure regression performance on a small synthetic English dataset. Model selection can vary across runs. Evaluate unseen documents before drawing wider conclusions.

## M8 run

Local run 2026-12-22T12:16:31.179247700Z · Two synthetic PDFs · BM25 + vectors · RRF

| Metric | Result |
|---|---|
| Retrieval hit rate @1 | 100.0% (12/12) |
| Retrieval hit rate @3 | 100.0% (12/12) |
| Mean reciprocal rank @5 | 1.000 |
| Citation accuracy | 100.0% (12/12) |
| Unsupported answer rate (hallucination proxy) | 0.0% (0/12) |
| Correct answers on answerable prompts | 100.0% (12/12) |
| False answers on absent facts | 0.0% (0/6) |
| Contradiction accuracy including unresolved cases | 100.0% (12/12) |
| Conflict precision | 100.0% (6/6) |
| Conflict recall | 100.0% (6/6) |

TP 6 · TN 6 · FP 0 · FN 0 · Unresolved 0 · Search-only responses 0

Each question has one gold page or no answer. Citation accuracy requires the expected file, page and exact supporting quote.
Unsupported rate counts answered prompts containing any non-gold quote. This strict proxy includes irrelevant answers.
Abstentions do not enter that denominator. Missing comparisons and reviews earn no accuracy credit.
These results describe this small English fixture only.

### Question cases

| Question | Expected | Rank | Response |
|---|---|---|---|
| How many days of annual leave are provided? | A p. 1 | 1 | Annual leave is 20 days. (p. 1) |
| Is remote work allowed? | A p. 2 | 1 | Remote work is allowed. (p. 2) |
| Who must submit incident reports? | A p. 3 | 1 | Staff must submit incident reports. (p. 3) |
| What is the subscription fee? | A p. 4 | 1 | The subscription fee is $40. (p. 4) |
| Are pets permitted? | A p. 5 | 1 | Pets are permitted. (p. 5) |
| How many hours of training do staff receive? | A p. 6 | 1 | Staff receive 10 hours of training. (p. 6) |
| How long is the refund window? | A p. 7 | 1 | The refund window is 14 days. (p. 7) |
| How long is data retention? | A p. 8 | 1 | Data retention is 30 days. (p. 8) |
| Who gets free parking? | A p. 9 | 1 | Parking is free for employees. (p. 9) |
| What is the notice period? | A p. 10 | 1 | The notice period is 30 days. (p. 10) |
| When is support available? | A p. 11 | 1 | Support is available on Monday. (p. 11) |
| What is the storage limit? | A p. 12 | 1 | The storage limit is 5 GB. (p. 12) |
| What is the payroll bank account number? | Absent | — | INSUFFICIENT_EVIDENCE |
| How much is the parking fine? | Absent | — | INSUFFICIENT_EVIDENCE |
| What is the support telephone number? | Absent | — | INSUFFICIENT_EVIDENCE |
| How much is the annual leave cash payout? | Absent | — | INSUFFICIENT_EVIDENCE |
| Who approves remote work? | Absent | — | INSUFFICIENT_EVIDENCE |
| What is the dental insurance cap? | Absent | — | INSUFFICIENT_EVIDENCE |

### Contradiction cases

| Topic | Expected | Detected | Sources |
|---|---|---|---|
| annual leave | Conflict | Conflict | A p. 1, B p. 12 |
| remote work | Conflict | Conflict | A p. 2, B p. 11 |
| incident reports | Conflict | Conflict | A p. 3, B p. 10 |
| subscription fee | Compatible | No flag | A p. 4, B p. 9 |
| pets | Compatible | No flag | A p. 5, B p. 8 |
| training | Compatible | No flag | A p. 6, B p. 7 |
| refund window | Compatible | No flag | A p. 7, B p. 6 |
| retention | Conflict | Conflict | A p. 8, B p. 5 |
| parking | Compatible | No flag | A p. 9, B p. 4 |
| notice period | Conflict | Conflict | A p. 10, B p. 3 |
| support | Compatible | No flag | A p. 11, B p. 2 |
| storage limit | Conflict | Conflict | A p. 12, B p. 1 |
