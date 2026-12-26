# DocuMind · PDF quality benchmark

Local run 2026-12-22T10:47:32.222539900Z · Two synthetic PDFs · BM25 + vectors · RRF

| Metric | Result |
|---|---|
| Retrieval hit rate @1 | 91.7% (11/12) |
| Retrieval hit rate @3 | 91.7% (11/12) |
| Mean reciprocal rank @5 | 0.917 |
| Citation accuracy | 100.0% (5/5) |
| Unsupported answer rate (hallucination proxy) | 0.0% (0/5) |
| Correct answers on answerable prompts | 41.7% (5/12) |
| False answers on absent facts | 0.0% (0/6) |
| Contradiction accuracy including unresolved cases | 75.0% (9/12) |
| Conflict precision | 100.0% (4/4) |
| Conflict recall | 66.7% (4/6) |

TP 4 · TN 5 · FP 0 · FN 2 · Unresolved 1 · Search-only responses 0

Each question has one gold page or no answer. Citation accuracy requires the expected file, page and exact supporting quote.
Unsupported rate counts answered prompts containing any non-gold quote. This strict proxy includes irrelevant answers.
Abstentions do not enter that denominator. Missing comparisons and reviews earn no accuracy credit.
These results describe this small English fixture only.

## Question cases

| Question | Expected | Rank | Response |
|---|---|---|---|
| How many days of annual leave are provided? | A p. 1 | 1 | INSUFFICIENT_EVIDENCE |
| Is remote work allowed? | A p. 2 | 1 | Remote work is allowed. (p. 2) |
| Who must submit incident reports? | A p. 3 | 1 | INSUFFICIENT_EVIDENCE |
| What is the subscription fee? | A p. 4 | 1 | The subscription fee is $40. (p. 4) |
| Are pets permitted? | A p. 5 | — | INSUFFICIENT_EVIDENCE |
| How many hours of training do staff receive? | A p. 6 | 1 | INSUFFICIENT_EVIDENCE |
| How long is the refund window? | A p. 7 | 1 | INSUFFICIENT_EVIDENCE |
| How long is data retention? | A p. 8 | 1 | INSUFFICIENT_EVIDENCE |
| Who gets free parking? | A p. 9 | 1 | INSUFFICIENT_EVIDENCE |
| What is the notice period? | A p. 10 | 1 | The notice period is 30 days. (p. 10) |
| When is support available? | A p. 11 | 1 | Support is available on Monday. (p. 11) |
| What is the storage limit? | A p. 12 | 1 | The storage limit is 5 GB. (p. 12) |
| What is the payroll bank account number? | Absent | — | INSUFFICIENT_EVIDENCE |
| How much is the parking fine? | Absent | — | INSUFFICIENT_EVIDENCE |
| What is the support telephone number? | Absent | — | INSUFFICIENT_EVIDENCE |
| How much is the annual leave cash payout? | Absent | — | INSUFFICIENT_EVIDENCE |
| Who approves remote work? | Absent | — | INSUFFICIENT_EVIDENCE |
| What is the dental insurance cap? | Absent | — | INSUFFICIENT_EVIDENCE |

## Contradiction cases

| Topic | Expected | Detected | Sources |
|---|---|---|---|
| annual leave | Conflict | Conflict | A p. 1, B p. 12 |
| remote work | Conflict | Conflict | A p. 2, B p. 11 |
| incident reports | Conflict | Conflict | A p. 3, B p. 10 |
| subscription fee | Compatible | No flag | A p. 4, B p. 9 |
| pets | Compatible | Missing pair | A p. 5, B p. 8 |
| training | Compatible | No flag | A p. 6, B p. 7 |
| refund window | Compatible | No flag | A p. 7, B p. 6 |
| retention | Conflict | Conflict | A p. 8, B p. 5 |
| parking | Compatible | No flag | A p. 9, B p. 4 |
| notice period | Conflict | No flag | A p. 10, B p. 3 |
| support | Compatible | No flag | A p. 11, B p. 2 |
| storage limit | Conflict | No flag | A p. 12, B p. 1 |
