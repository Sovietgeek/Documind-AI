# Spring API reference

## EvaluationController

### com.documind.evaluation.EvaluationController.reports()

`GET /api/v1/evaluations`

Returns the three bundled synthetic Atlas runs in the accounts edition. No project or user data is queried.

[Projects](projects-api.md) has a separate guide. This inventory covers controller mappings across profiles. Availability depends on the active profile and permissions.

## ConversationController

### com.documind.chat.ConversationController.list(Long, int)

`GET /api/v1/documents/{id}/conversations`

### com.documind.chat.ConversationController.messages(Long, int)

`GET /api/v1/conversations/{id}/messages`

## DocumentChatController

### com.documind.chat.DocumentChatController.ask(Long, ChatRequest)

`POST /api/v1/documents/{id}/ask`

## CapabilitiesController

### com.documind.controller.CapabilitiesController.capabilities()

`GET /api/v1/capabilities`

## DocumentController

### com.documind.controller.DocumentController.upload(MultipartFile)

`POST /api/v1/documents`

### com.documind.controller.DocumentController.list(int, int)

`GET /api/v1/documents`

### com.documind.controller.DocumentController.get(Long)

`GET /api/v1/documents/{id}`

### com.documind.controller.DocumentController.original(Long)

`GET /api/v1/documents/{id}/original`

Returns the current owner's PDF with caching disabled. Missing or inaccessible IDs return 404.

### com.documind.controller.DocumentController.pages(Long, int, int)

`GET /api/v1/documents/{id}/pages`

### com.documind.controller.DocumentController.chunks(Long, int, int)

`GET /api/v1/documents/{id}/chunks`

### com.documind.controller.DocumentController.reindex(Long)

`POST /api/v1/documents/{id}/reindex`

### com.documind.controller.DocumentController.indexStatus(Long)

`GET /api/v1/documents/{id}/index-status`

## HealthController

### com.documind.controller.HealthController.health()

`GET /api/v1/health`

## DriftController

### com.documind.drift.DriftController.history(long)

`GET /api/v1/projects/{project}/drift`

### com.documind.drift.DriftController.bind(long, Pair)

`POST /api/v1/projects/{project}/drift/bindings`

### com.documind.drift.DriftController.review(long, long, Review)

`POST /api/v1/projects/{project}/drift/checks/{id}/reviews`

### com.documind.drift.DriftController.retire(long, long, Snapshot)

`POST /api/v1/projects/{project}/drift/bindings/{id}/retire`

## KnowledgeController

### com.documind.knowledge.KnowledgeController.versions(long)

`GET /api/v1/projects/{project}/versions`

### com.documind.knowledge.KnowledgeController.publish(long, PdfVersions.Update)

`POST /api/v1/projects/{project}/versions`

### com.documind.knowledge.KnowledgeController.report(long, long)

`GET /api/v1/projects/{project}/versions/{current}`

### com.documind.knowledge.KnowledgeController.ask(long, KnowledgeService.Question)

`POST /api/v1/projects/{project}/questions`

### com.documind.knowledge.KnowledgeController.history(long)

`GET /api/v1/projects/{project}/questions`

### com.documind.knowledge.KnowledgeController.threads(long)

`GET /api/v1/projects/{project}/threads`

### com.documind.knowledge.KnowledgeController.thread(long, UUID)

`GET /api/v1/projects/{project}/threads/{thread}`

### com.documind.knowledge.KnowledgeController.draft(long, long)

`POST /api/v1/projects/{project}/drift/checks/{check}/draft`

## OperationsController

### com.documind.operations.OperationsController.removeProject(long, long)

`POST /api/v1/projects/{project}/remove`

### com.documind.operations.OperationsController.removeDocument(long)

`POST /api/v1/documents/{document}/remove`

### com.documind.operations.OperationsController.summary()

`GET /api/v1/operations`

## RetrievalController

### com.documind.retrieval.RetrievalController.searchDocument(Long, String, Integer)

`GET /api/v1/documents/{id}/search`

### com.documind.retrieval.RetrievalController.search(String, Long, Integer)

`GET /api/v1/search`

## AccountController

### com.documind.security.AccountController.session(CsrfToken, Principal)

`GET /api/v1/session`

### com.documind.security.AccountController.register(Registration)

`POST /api/v1/register`

## ImportController

### com.documind.sources.ImportController.enqueue(long, String, List)

`POST /api/v1/projects/{project}/imports/jobs`

### com.documind.sources.ImportController.github(long, String)

`POST /api/v1/projects/{project}/imports/jobs/github`

### com.documind.sources.ImportController.latest(long)

`GET /api/v1/projects/{project}/imports/jobs`

## SourceController

### com.documind.sources.SourceController.upload(long, String, List)

`POST /api/v1/projects/{project}/imports`

### com.documind.sources.SourceController.list(long)

`GET /api/v1/projects/{project}/revisions`

### com.documind.sources.SourceController.detail(long, long)

`GET /api/v1/projects/{project}/revisions/{revision}`

### com.documind.sources.SourceController.file(long, long, long)

`GET /api/v1/projects/{project}/revisions/{revision}/files/{file}`

## QualityController

### com.documind.drift.QualityController.quality(long, long)

`GET /api/v1/projects/{project}/revisions/{revision}/quality`

Returns literal route coverage, active review counts, unmatched source locations and scan issues for an owned snapshot.

## PdfTaskController

### com.documind.knowledge.PdfTaskController.submit(long, MultipartFile, Long)

`POST /api/v1/projects/{project}/pdf-tasks`

### com.documind.knowledge.PdfTaskController.inbox(long)

`GET /api/v1/projects/{project}/pdf-tasks`

### com.documind.knowledge.PdfTaskController.read(long, UUID)

`POST /api/v1/projects/{project}/pdf-tasks/{id}/read`

### com.documind.knowledge.PdfTaskController.retry(long, UUID)

`POST /api/v1/projects/{project}/pdf-tasks/{id}/retry`
