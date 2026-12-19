# DocuMind | Interview guide

## 30-second pitch

“New joiners often know the question but don't know which policy or engineering guide to open. I built DocuMind to retrieve a relevant passage and let them check the source page. My Spring Boot service isolates accounts, indexes PDFs in Qdrant, and can generate cited answers through a local model. I also built a browser edition so someone can try multi-document search without setting up a model. It tracks unanswered questions to help identify missing documentation.”

## Public demo

Open [DocuMind](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/). No ChatGPT account is needed. Select the expense question and Extract AI answer. The first model download is about 90 MB. I tested the answer “within 30 days of purchase” on page 1. For the distinctive part, use Knowledge gaps, Check dental coverage, return to Knowledge gaps and add the sample policy. The earlier miss now has a verifiable page. In an interview explain how you would measure false matches with a labelled evaluation set.

## Demo in three minutes

1. Open the browser edition. Ask **What is the code review process?** Open Engineering playbook, page 2. Explain that the sample policies are fictional and the result is a quotation.
2. Ask **Are dental benefits included?** Show Knowledge gaps. Create a TXT file containing “Dental benefits are included after 90 days.” Upload it and recheck the question. The upload automatically rechecks old questions. New evidence shows the matching page for review. Explain that retrieval can miss synonyms, so a gap is a lead for a human reviewer.
3. Open http://localhost:8081/ on your laptop. Create a test account, choose the bundled sample and ask **Where is the extracted page text stored?** Check the page 2 source and reopen the saved conversation. Be prepared to show a timeout or a no-evidence fallback if the model is unavailable.

## Interview mein architecture kaise samjhaun?

**Q. AI ka role kya hai?** Nomic document ke har text chunk aur user ke question ko 768 numbers ki vector mein encode karta hai. Qdrant cosine similarity se relevant chunks rank karta hai. Llama un chunks ko evidence ki tarah use karke short answer likhta hai. Browser edition BM25 se passages retrieve karti hai aur optional DistilBERT top passage se exact quote select karta hai. Supabase sirf manually saved questions aur login handle karta hai.

**Q. MySQL aur Qdrant dono kyun?** MySQL canonical text, page numbers, users, conversations aur stored vectors rakhta hai. Qdrant fast similarity search karta hai. Same embedding space mein Qdrant index dobara bana sakte hain. Model badalne par text ko phir se embed karna padta hai.

**Q. Do users ka data kaise separate hai?** Spring Security session se identity milti hai. Server usse owner ID resolve karta hai. Document lookup owner ke saath hota hai. Qdrant query mein owner filter lagta hai. Answer ke sources ko MySQL se dobara check karte hain. AccountIntegrationTest do sessions se ownership test karta hai.

**Q. Kya citation correct answer guarantee karti hai?** Nahi. Invalid source numbers strip hote hain aur valid citation na ho toh fallback milta hai. Sentence cited page se genuinely supported hai ya nahi, uske liye human evaluation chahiye.

**Q. Slow model ke dauran database connection?** Model call ke baad ek short transaction mein question, answer aur citation snapshots save karte hain. Model call fail ho toh completed exchange save nahi hota. Thread history saved hai, lekin prompt mein past turns automatically include nahi hote.

**Q. BM25 kaise kaam karta hai?** Common words remove karke word counts store karte hain. Rare terms ko zyada weight milta hai, repeated words ka benefit gradually kam hota hai aur paragraph length adjust hoti hai. Browser version kam se kam aadhe distinct query terms match hone par top three passages dikhata hai. Yeh threshold heuristic hai. Equivalent normalized keywords se gaps group karte hain.

**Q. Scale kaise karoge?** Abhi PDF ingestion synchronous hai. Pehle upload ko private object storage mein save karunga, phir idempotent job queue, retries aur progress state add karunga. Public rollout se pehle quotas, verified accounts, deletion policy aur restore test chahiye. Latency p95 aur retrieval recall@k ko labelled questions par evaluate karunga. Test count accuracy metric nahi hai.

## Code reading order

Paths below start under src/main/java/com/documind unless stated otherwise.

| Change | Start here |
|---|---|
| Login rules, BCrypt, CSRF, current user | security/AccountSecurity.java and security/AccountController.java |
| Limits and upload pipeline | service/PdfUploadValidator.java and service/DocumentService.java |
| Split text without losing page location | chunking/ChunkingService.java |
| Document vs query vectors | embedding/EmbeddingService.java |
| Qdrant indexing and owner filters | vector/VectorIndexingService.java and retrieval/RetrievalService.java |
| Resolve references before prompting | chat/RetrievedSourceResolver.java |
| Question flow and validation | chat/DocumentChatService.java and chat/AnswerCitationValidator.java |
| Prompts and model settings | src/main/resources/prompts and application-ollama.properties |
| Conversation writes and history | chat/ChatPersistenceService.java and chat/ConversationService.java |
| Database schema | src/main/resources/db/migration. Add a new Flyway migration for changes. |
| Browser edition | documind-web/dist/library.mjs, search.mjs and app.mjs. PDF.js files are vendored dependencies. |

## Reproducible setup

Use PowerShell 7, JDK 21, Docker Desktop and a running Ollama server with llama3.2:3b and nomic-embed-text:latest installed. The existing laptop already has both. The first launch creates an ignored .env.accounts.local file. Keep that file with your local volumes.

~~~powershell
ollama list
docker compose up -d --wait
.\mvnw.cmd clean verify
# Continue after BUILD SUCCESS
docker compose stop
.\start-accounts.ps1
# Optional live verification creates a synthetic account with sample data
.\verify-ollama.ps1
~~~

To stop just the account stack, run the following. Keep the volumes for your next demo.

~~~powershell
docker compose -p documind-accounts --env-file .env.accounts.local -f compose.demo.yaml down
~~~

The accounts stack and the offline demo stack use separate volumes and ports. Do not expose the shared demo profile publicly. The browser edition is a separate Sites Git checkout with a Supabase publishable key and per-user database access rules. From documind-web, run node --test search.test.mjs and serve dist with a local HTTP server. The browser stores extracted text and recent questions on the current profile. Use synthetic data on a shared laptop.

## Resume bullets

- Built a Java 21 and Spring Boot document assistant with account-scoped PDF retrieval, Qdrant vector search, local Ollama integration and persistent MySQL conversation history.
- Implemented source validation, refusal on missing citations and a separate browser-based BM25 search demo with document previews and unanswered-question tracking.
- Verified backend behavior with 144 automated tests and covered browser retrieval with eight Node tests. The automated Java suite mocks chat generation.

Avoid claiming organization-level roles, measured accuracy, public cloud inference or production traffic until verified.

