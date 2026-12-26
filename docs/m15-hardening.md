# M15 · Security and capacity checks

## Request path

1. Spring Security checks the session and CSRF token. [AccountThrottle](../src/main/java/com/documind/security/AccountThrottle.java) runs before password verification for account mode. Each client address has independent fixed-minute budgets of 15 login requests and 10 registrations. Successes also count. A 429 includes Retry-After. State is capped at 10,000 route/address pairs per minute per instance.
2. [PdfUploadValidator](../src/main/java/com/documind/service/PdfUploadValidator.java) checks declared size, filename, MIME type, actual byte count, version header and trailing EOF marker. A PDF extension alone cannot pass. Re-export PDFs with extra data after the final marker. Browser clients can receive a 422 before a job appears in notifications.
3. [PdfTaskController](../src/main/java/com/documind/knowledge/PdfTaskController.java) checks ownership and locks the owner row before counting unfinished tasks across projects. New submissions and retries share a five-task cap. One background task runs locally at a time. The synchronous route admits two concurrent operations and releases capacity in a finally block, including on failure. Servlet multipart parsing may already have run before this gate.
4. [PdfSafety](../src/main/java/com/documind/service/PdfSafety.java) checks the loaded catalog before extraction. It rejects encrypted documents, executable catalog open actions, additional catalog actions, named JavaScript, an embedded file name tree and XFA forms. The text budget is 150,000 glyphs or raw characters per page and 2,000,000 characters per document including reconstructed rows. Cloud defaults also cap uploads at 10 MB and 100 pages.
5. [GlobalExceptionHandler](../src/main/java/com/documind/exception/GlobalExceptionHandler.java) maps multipart errors to 400 and temporary database failures to 503. Application errors retain their existing codes. The handler avoids logging exception messages and raw stack traces.

## Operational limits

- These defaults are initial capacity choices. Measure peak memory, queue wait and p95 latency on the intended hardware before increasing concurrency. The tests verify behavior under contention, without establishing production throughput.
- Run only the accounts configuration behind HTTPS. Restrict container access to the trusted proxy. Have it replace forwarded headers and enforce request limits. Multiple replicas need a shared rate limiter. Shared networks may encounter IP limits.
- PDF checks cover selected features. They cannot guarantee harmless input or bound all PDFBox allocations. For untrusted public uploads isolate parsing and OCR with memory and CPU limits, scan for malware, and define retention and deletion policies. Test backups and restore before launch.
- Validate the target environment separately. The local suite uses isolated MySQL and Qdrant. The browser check uses synthetic accounts on the local accounts app.

## Verification

Run `./mvnw.cmd test` with DB_URL, DB_USERNAME, DB_PASSWORD, QDRANT_HOST, QDRANT_PORT and DOCUMIND_STORAGE_DIR pointing to disposable test resources. Build the frontend with `npm run build` in prototype. Run `node checks/account-workspace.cjs` with Playwright installed and the local frontend and accounts backend running.

Design references include the OWASP [file upload guidance](https://cheatsheetseries.owasp.org/cheatsheets/File_Upload_Cheat_Sheet.html) and [authentication guidance](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html).

The M15 run passed 267 tests with five skipped. The frontend build and the browser check also passed. The browser check verified rejection of a truncated upload, recovery after a failed background job, valid PDF upload, owner isolation, cited answers and automatic rechecks.
