package com.documind;

import com.documind.entity.Conversation;
import com.documind.entity.Document;
import com.documind.repository.ConversationRepository;
import com.documind.repository.DocumentRepository;
import com.documind.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountIntegrationTest {
	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired DocumentRepository documents;
	@Autowired ConversationRepository conversations;
	@Autowired com.documind.storage.FileStorage storage;

	@Test
	void pdfInboxIsPrivateAndOnlyFinishedTasksCanBeAcknowledged() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var visitor = registerAndLogin(UUID.randomUUID() + "@example.org");
		long project = createProject(owner);
		String path = "/api/v1/projects/" + project + "/pdf-tasks";
		String id = UUID.randomUUID().toString();
		db.sql("""
				INSERT INTO pdf_tasks(id, project_id, filename, digest, state)
				VALUES (?, ?, 'private.pdf', 'test', 'QUEUED')
				""").params(id, project).update();
		mvc.perform(get(path).session(visitor)).andExpect(status().isNotFound());
		projectPost(visitor, path + "/" + id + "/read", "{}").andExpect(status().isNotFound());
		projectPost(owner, path + "/" + id + "/read", "{}").andExpect(status().isNoContent());
		mvc.perform(get(path).session(owner)).andExpect(jsonPath("$[0].seen").value(false));
		db.sql("UPDATE pdf_tasks SET state = 'FAILED' WHERE id = ?").param(id).update();
		projectPost(owner, path + "/" + id + "/read", "{}").andExpect(status().isNoContent());
		mvc.perform(get(path).session(owner)).andExpect(jsonPath("$[0].seen").value(true));
		projectPost(owner, path + "/" + id + "/retry", "{}").andExpect(status().isBadRequest());
	}

	@Test
	void originalPdfIsPrivateAndUncached() throws Exception {
		String email = UUID.randomUUID() + "@example.org";
		var owner = registerAndLogin(email);
		var visitor = registerAndLogin(UUID.randomUUID() + "@example.org");
		byte[] bytes = "%PDF-1.7 fixture".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
		String key = storage.store(bytes);
		try {
			var document = documents.save(new Document(users.findByEmail(email).orElseThrow(),
					"notes.pdf", key, "application/pdf", bytes.length, "b".repeat(64), 1));
			String url = "/api/v1/documents/" + document.getId() + "/original";
			mvc.perform(get(url)).andExpect(status().is3xxRedirection());
			mvc.perform(get(url).session(visitor)).andExpect(status().isNotFound());
			var response = mvc.perform(get(url).session(owner)).andExpect(status().isOk())
					.andReturn().getResponse();
			org.assertj.core.api.Assertions.assertThat(response.getContentAsByteArray()).isEqualTo(bytes);
			org.assertj.core.api.Assertions.assertThat(response.getContentType()).isEqualTo("application/pdf");
			org.assertj.core.api.Assertions.assertThat(response.getHeader("Cache-Control")).contains("no-store");
		} finally {
			// Database rollback does not remove uploaded files.
			storage.delete(key);
		}
	}

	@Test
	void benchmarkRequiresLoginAndReturnsOnlyBundledCases() throws Exception {
		String path = "/api/v1/evaluations";
		mvc.perform(get(path)).andExpect(status().is3xxRedirection());
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var payload = mvc.perform(get(path).session(owner)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		java.util.List<String> versions = JsonPath.read(payload, "$[*].version");
		org.assertj.core.api.Assertions.assertThat(versions).containsExactly("M4", "M5", "M8.3");
		java.util.List<Boolean> matches = JsonPath.read(payload, "$[2].cases[*].exactAnswer");
		org.assertj.core.api.Assertions.assertThat(matches).hasSize(40).filteredOn(Boolean::booleanValue).hasSize(7);
	}

	@Test
	void requiresLoginAndCsrf() throws Exception {
		mvc.perform(get("/api/v1/documents")).andExpect(status().is3xxRedirection());
		mvc.perform(post("/api/v1/register")).andExpect(status().isForbidden());
	}

	@Test
	void keepsDocumentsAndConversationsPrivate() throws Exception {
		String email = UUID.randomUUID() + "@example.org";
		var owner = registerAndLogin(email);
		var visitor = registerAndLogin(UUID.randomUUID() + "@example.org");
		var user = users.findByEmail(email).orElseThrow();
		var document = documents.save(new Document(user, "private.pdf", "test/" + UUID.randomUUID(),
				"application/pdf", 200, "a".repeat(64), 1));
		var conversation = conversations.save(new Conversation(user, document, "Example"));
		for (String route : new String[]{"/api/v1/documents/" + document.getId(),
				"/api/v1/conversations/" + conversation.getId() + "/messages"}) {
			mvc.perform(get(route).session(owner)).andExpect(status().isOk());
			mvc.perform(get(route).session(visitor)).andExpect(status().isNotFound());
		}
		mvc.perform(post("/logout").session(owner).header("X-CSRF-TOKEN", token(owner)))
				.andExpect(status().is3xxRedirection());
		org.assertj.core.api.Assertions.assertThat(owner.isInvalid()).isTrue();
	}

	private static final java.util.concurrent.atomic.AtomicInteger clientIds = new java.util.concurrent.atomic.AtomicInteger();

	private MockHttpSession registerAndLogin(String email) throws Exception {
		// Each fixture represents a different client. Rate limits are tested separately with a fixed clock.
		String ip = "2001:db8::" + Integer.toHexString(clientIds.incrementAndGet());
		org.springframework.test.web.servlet.request.RequestPostProcessor client = request -> {
			request.setRemoteAddr(ip);
			return request;
		};
		var session = new MockHttpSession();
		String password = UUID.randomUUID().toString();
		mvc.perform(post("/api/v1/register").with(client).session(session).header("X-CSRF-TOKEN", token(session))
						.contentType("application/json")
						.content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isCreated());
		mvc.perform(post("/login").with(client).session(session).header("X-CSRF-TOKEN", token(session))
						.param("username", email).param("password", password))
				.andExpect(status().is3xxRedirection());
		return session;
	}

	@Autowired org.springframework.jdbc.core.simple.JdbcClient db;
	@Autowired com.documind.projects.JobLeaseStore leases;

	@Test
	void projectOwnershipAndOptimisticUpdates() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var other = registerAndLogin(UUID.randomUUID() + "@example.org");
		String base = "/api/v1/projects";
		mvc.perform(post(base).session(owner).contentType("application/json")
				.content("{\"name\":\"Atlas\"}")).andExpect(status().isForbidden());
		projectPost(owner, base, "{\"name\":\"  \"}").andExpect(status().isBadRequest());
		long id = createProject(owner);
		String path = base + "/" + id;
		mvc.perform(get(path).session(other)).andExpect(status().isNotFound());
		mvc.perform(get(base).session(other)).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string("[]"));
		String rename = "{\"name\":\"Release\",\"generation\":0}";
		projectPost(other, path + "/rename", rename).andExpect(status().isNotFound());
		projectPost(owner, path + "/rename", rename).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.generation").value(1));
		projectPost(owner, path + "/rename", rename).andExpect(status().isConflict());
		mvc.perform(get(path).session(owner)).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.name").value("Release"));
	}

	@Test
	void onlyCurrentLeaseCanCompleteWork() throws Exception {
		long project = createProject(registerAndLogin(UUID.randomUUID() + "@example.org"));
		db.sql("INSERT INTO jobs(project_id, kind, dedupe_key, payload) VALUES (?, 'IMPORT', 'test', '{}')")
				.param(project).update();
		long id = db.sql("SELECT id FROM jobs WHERE project_id = ?").param(project).query(Long.class).single();
		var first = leases.claim(id).orElseThrow();
		org.assertj.core.api.Assertions.assertThat(leases.claim(id)).isEmpty();
		db.sql("UPDATE jobs SET lease_until = NOW() - INTERVAL 1 SECOND WHERE id = ?").param(id).update();
		var second = leases.claim(id).orElseThrow();
		org.assertj.core.api.Assertions.assertThat(leases.complete(id, first)).isFalse();
		org.assertj.core.api.Assertions.assertThat(leases.complete(id, second)).isTrue();
		org.assertj.core.api.Assertions.assertThat(leases.claim(id)).isEmpty();
	}

	@Test
	void snapshotsAreVersionedAndPrivate() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var visitor = registerAndLogin(UUID.randomUUID() + "@example.org");
		String base = "/api/v1/projects/" + createProject(owner);
		String other = "/api/v1/projects/" + createProject(owner);
		long first = uploadSnapshot(owner, base, "POST /old");
		org.assertj.core.api.Assertions.assertThat(uploadSnapshot(owner, base, "POST /old")).isEqualTo(first);
		org.assertj.core.api.Assertions.assertThat(uploadSnapshot(owner, base, "POST /new")).isNotEqualTo(first);
		String path = "/revisions/" + first;
		var detail = mvc.perform(get(base + path).session(owner)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		Number file = JsonPath.read(detail, "$.routes[0].fileId");
		String source = path + "/files/" + file;
		mvc.perform(get(base + source).session(owner)).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.body").value("POST /old"));
		for (String route : new String[]{path, source}) {
			mvc.perform(get(base + route).session(visitor)).andExpect(status().isNotFound());
			mvc.perform(get(other + route).session(owner)).andExpect(status().isNotFound());
		}
	}

	@Test
	void reviewHistoryIsPrivateAndRecheckedOnImport() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var other = registerAndLogin(UUID.randomUUID() + "@example.org");
		String base = "/api/v1/projects/" + createProject(owner);
		String drift = base + "/drift";
		String code = "@RestController class A { @PostMapping(\"/new\") void add() {} }";
		long rev = uploadSnapshot(owner, base, "# Add\nPOST /old", code);
		String quality = base + "/revisions/" + rev + "/quality";
		mvc.perform(get(quality).session(other)).andExpect(status().isNotFound());
		mvc.perform(get(quality)).andExpect(status().is3xxRedirection());
		var ids = db.sql("""
				SELECT e.id FROM route_evidence e JOIN source_files f ON e.file_id = f.id
				WHERE f.revision_id = ? ORDER BY e.kind DESC
				""").param(rev).query(Long.class).list();
		String pair = "{\"revision\":%d,\"guideId\":%d,\"codeId\":%d}".formatted(rev, ids.getFirst(), ids.getLast());
		projectPost(other, drift + "/bindings", pair).andExpect(status().isNotFound());
		projectPost(owner, drift + "/bindings", pair).andExpect(status().isOk());
		projectPost(owner, drift + "/bindings", pair).andExpect(status().isConflict());
		mvc.perform(get(drift).session(other)).andExpect(status().isNotFound());
		var result = mvc.perform(get(drift).session(owner)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		Number check = JsonPath.read(result, "$[0].id");
		projectPost(owner, base + "/questions", "{\"question\":\"POST add\",\"revision\":" + rev + "}")
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
						.jsonPath("$.differences[0].code.text").value("Spring mapping · A.add() → POST /new"));
		String draft = drift + "/checks/" + check + "/draft";
		projectPost(other, draft, "{}").andExpect(status().isNotFound());
		projectPost(owner, draft, "{}").andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.guide.path").value("README.md"))
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.guide.firstLine").value(2))
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.spring.path").value("A.java"))
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.edit.markdown").doesNotExist())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.replacement").value("POST /new"));
		String review = drift + "/checks/" + check + "/reviews";
		String body = "{\"revision\":%d,\"decision\":\"CONFIRMED\",\"reason\":\"Direct call\"}".formatted(rev);
		projectPost(other, review, body).andExpect(status().isNotFound());
		projectPost(owner, review, body).andExpect(status().isOk());
		var report = mvc.perform(get(quality).session(owner)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		org.assertj.core.api.Assertions.assertThat(JsonPath.<Integer>read(report, "$.reviews.confirmed")).isOne();
		org.assertj.core.api.Assertions.assertThat(JsonPath.<Integer>read(report, "$.endpoints.matched")).isZero();
		projectPost(owner, draft, "{}").andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.edit.markdown").value("# Add\nPOST /new"));
		projectPost(owner, review, body).andExpect(status().isConflict());
		uploadSnapshot(owner, base, "# Add\n\nPOST /old", code);
		projectPost(owner, draft, "{}").andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.edit.markdown").doesNotExist());
		uploadSnapshot(owner, base, "# Add\nPOST /new", "class {");
		uploadSnapshot(owner, base, "# Add\nPOST /new", code);
		projectPost(owner, review, body).andExpect(status().isConflict());
		var history = mvc.perform(get(drift).session(owner)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		java.util.List<String> states = JsonPath.read(history, "$[*].state");
		org.assertj.core.api.Assertions.assertThat(states)
				.containsExactly("FIXED", "UNKNOWN", "CONFIRMED", "CONFIRMED");
	}

	private long uploadSnapshot(MockHttpSession owner, String base, String text) throws Exception {
		return uploadSnapshot(owner, base, text, null);
	}

	private long uploadSnapshot(MockHttpSession owner, String base, String text, String code) throws Exception {
		var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(base + "/imports")
				.file(new org.springframework.mock.web.MockMultipartFile("files", "README.md", "text/plain",
						text.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
				.param("release", "fixture").session(owner).header("X-CSRF-TOKEN", token(owner));
		if (code != null) {
			request.file(new org.springframework.mock.web.MockMultipartFile("files", "A.java", "text/plain",
					code.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		}
		var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
		Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.revisionId");
		return id.longValue();
	}

	@Test
	void projectAnswersRespectTheSelectedEvidence() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var visitor = registerAndLogin(UUID.randomUUID() + "@example.org");
		String base = "/api/v1/projects/" + createProject(owner);
		String another = "/api/v1/projects/" + createProject(owner);
		long revision = uploadSnapshot(owner, base, "# Billing\nGET /billing");
		String query = "{\"question\":\"billing\",\"revision\":" + revision + "}";
		projectPost(visitor, base + "/questions", query).andExpect(status().isNotFound());
		projectPost(owner, another + "/questions", query).andExpect(status().isNotFound());
		projectPost(owner, base + "/questions", "{\"question\":\"x\",\"documents\":[-1]}")
				.andExpect(status().isNotFound());
		projectPost(owner, base + "/questions", query).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.hits[0].lexicalRank").value(1));
		mvc.perform(get(base + "/questions").session(visitor)).andExpect(status().isNotFound());
		mvc.perform(get(base + "/questions").session(owner)).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[0].question").value("billing"));
		mvc.perform(get(another + "/questions").session(owner)).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string("[]"));
	}

	@Test
	void removalIsScopedAndDoesNotLeaveProjectHistory() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var visitor = registerAndLogin(UUID.randomUUID() + "@example.org");
		String base = "/api/v1/projects/" + createProject(owner);
		uploadSnapshot(owner, base, "GET /hello");
		projectPost(visitor, base + "/remove?generation=0", "{}").andExpect(status().isNotFound());
		projectPost(owner, base + "/remove?generation=1", "{}").andExpect(status().isConflict());
		projectPost(owner, base + "/remove?generation=0", "{}").andExpect(status().isOk());
		mvc.perform(get(base).session(owner)).andExpect(status().isNotFound());
		mvc.perform(get(base + "/revisions").session(owner)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/operations").session(owner)).andExpect(status().isOk());
	}

	@Autowired com.documind.sources.ImportQueue queue;

	@Test
	void githubChecksOwnershipBeforeValidatingTheUrl() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var other = registerAndLogin(UUID.randomUUID() + "@example.org");
		String path = "/api/v1/projects/" + createProject(owner) + "/imports/jobs/github";
		mvc.perform(post(path).param("repository", "invalid").session(other).header("X-CSRF-TOKEN", token(other)))
				.andExpect(status().isNotFound());
		mvc.perform(post(path).param("repository", "invalid").session(owner).header("X-CSRF-TOKEN", token(owner)))
				.andExpect(status().isUnprocessableEntity());
	}

	@Test
	@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "github.live", matches = "true")
	void importsPublicDefaultBranchIntoPrivateProject() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		String path = "/api/v1/projects/" + createProject(owner) + "/imports/jobs";
		mvc.perform(post(path + "/github").param("repository", "https://github.com/Sovietgeek/Documind-AI")
				.session(owner).header("X-CSRF-TOKEN", token(owner))).andExpect(status().isAccepted());
		queue.tick();
		mvc.perform(get(path).session(owner)).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.state").value("DONE"));
	}

	@Test
	void identicalSnapshotsKeepDistinctSuccessfulPullRequestsPrivate() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var other = registerAndLogin(UUID.randomUUID() + "@example.org");
		long project = createProject(owner);
		String base = "/api/v1/projects/" + project;
		long revision = uploadSnapshot(owner, base, "GET /hello");
		String path = base + "/revisions/" + revision;
		for (int number : new int[]{1, 2, 1, 3}) {
			db.sql("""
					INSERT INTO jobs(project_id, kind, dedupe_key, payload, state, result_revision,
					                 github_repository, pull_number, commit_sha)
					VALUES (?, 'SNAPSHOT', ?, JSON_OBJECT(), ?, ?, 'team/demo', ?, ?)
					""").params(project, UUID.randomUUID().toString(), number == 3 ? "FAILED" : "DONE",
					revision, number, "a".repeat(40)).update();
		}
		mvc.perform(get(path).session(other)).andExpect(status().isNotFound());
		var payload = mvc.perform(get(path).session(owner)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		java.util.List<Integer> numbers = JsonPath.read(payload, "$.origins[*].pullNumber");
		org.assertj.core.api.Assertions.assertThat(numbers).containsExactly(1, 2);
	}

	@Test
	void backgroundImportPublishesOnceAndClearsRawPayload() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		var other = registerAndLogin(UUID.randomUUID() + "@example.org");
		long project = createProject(owner);
		String path = "/api/v1/projects/" + project + "/imports/jobs";
		for (String file : new String[]{"README.md", "invalid.exe"}) {
			var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(path)
					.file(new org.springframework.mock.web.MockMultipartFile("files", file, "text/plain",
							"GET /hello".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
					.param("release", "queued").session(owner).header("X-CSRF-TOKEN", token(owner));
			mvc.perform(request).andExpect(status().isAccepted());
			mvc.perform(get(path).session(other)).andExpect(status().isNotFound());
			queue.tick();
			String state = file.endsWith(".md") ? "DONE" : "FAILED";
			mvc.perform(get(path).session(owner)).andExpect(status().isOk())
					.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.state").value(state));
		}
		org.assertj.core.api.Assertions.assertThat(db.sql("SELECT COUNT(*) FROM source_revisions WHERE project_id=?")
				.param(project).query(Long.class).single()).isOne();
		org.assertj.core.api.Assertions.assertThat(db.sql("SELECT SUM(JSON_LENGTH(payload)) FROM jobs WHERE project_id=?")
				.param(project).query(Long.class).single()).isZero();
	}

	@Test
	void pdfRemovalRevokesLinkedAnswersAndQueuesCleanupOnlyForOwner() throws Exception {
		String email = UUID.randomUUID() + "@example.org";
		var owner = registerAndLogin(email);
		var other = registerAndLogin(UUID.randomUUID() + "@example.org");
		var document = new Document(users.findByEmail(email).orElseThrow(), "test.pdf", "test/" + UUID.randomUUID(),
				"application/pdf", 200, "b".repeat(64), 1);
		document.markFailed("fixture");
		long id = documents.saveAndFlush(document).getId();
		long project = createProject(owner);
		db.sql("INSERT INTO project_answers(project_id,question,document_ids,response_json) VALUES (?,'test',JSON_ARRAY(?),'{}')")
				.params(project, id).update();
		String path = "/api/v1/documents/" + id + "/remove";
		projectPost(other, path, "{}").andExpect(status().isNotFound());
		projectPost(owner, path, "{}").andExpect(status().isOk());
		org.assertj.core.api.Assertions.assertThat(db.sql("SELECT COUNT(*) FROM project_answers WHERE project_id=?")
				.param(project).query(Long.class).single()).isZero();
		org.assertj.core.api.Assertions.assertThat(db.sql("SELECT COUNT(*) FROM pdf_cleanup WHERE document_id=?")
				.param(id).query(Long.class).single()).isOne();
	}

	private long createProject(MockHttpSession owner) throws Exception {
		var result = projectPost(owner, "/api/v1/projects", "{\"name\":\"Atlas\"}")
				.andExpect(status().isCreated()).andReturn();
		Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
		return id.longValue();
	}

	private org.springframework.test.web.servlet.ResultActions projectPost(
			MockHttpSession user, String path, String body) throws Exception {
		return mvc.perform(post(path).session(user).header("X-CSRF-TOKEN", token(user))
				.contentType("application/json").content(body));
	}

	private String token(MockHttpSession session) throws Exception {
		var result = mvc.perform(get("/api/v1/session").session(session))
				.andExpect(status().isOk()).andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.csrf");
	}

	@Test
	void queueCapacityAppliesAcrossProjectsOfOneOwner() throws Exception {
		var owner = registerAndLogin(UUID.randomUUID() + "@example.org");
		long project = createProject(owner);
		for (int i = 0; i < 5; i++) {
			db.sql("""
					INSERT INTO pdf_tasks(id, project_id, filename, digest, state)
					VALUES (?, ?, 'queued.pdf', ?, 'QUEUED')
					""").params(UUID.randomUUID().toString(), project, "pending-" + i).update();
		}
		String retry = "/api/v1/projects/" + createProject(owner) + "/pdf-tasks/" + UUID.randomUUID() + "/retry";
		projectPost(owner, retry, "{}").andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.code").value("UPLOAD_QUEUE_FULL"));
	}
}
