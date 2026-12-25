package com.documind.knowledge;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.time.Duration;

import java.util.*;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Local-only HTTP client. A fresh session and project isolate each evaluation. */
final class LiveWorkspace {
    private static final String BASE = Boolean.getBoolean("quality.baseline")
            ? "http://127.0.0.1:18842" : "http://127.0.0.1:8081";
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    private final JsonMapper json = JsonMapper.builder().build();
    private String csrf;

    long createProject() throws Exception {
        String email = "bench-" + UUID.randomUUID() + "@example.org";
        String password = UUID.randomUUID().toString();
        csrf = session().get("csrf").asString();
        post("/api/v1/register", Map.of("email", email, "password", password));
        send("/login", "application/x-www-form-urlencoded",
                ("username=" + URLEncoder.encode(email, UTF_8) + "&password=" + password).getBytes(UTF_8));
        var principal = session();
        if (!email.equals(principal.get("email").asString())) throw new IllegalStateException("Login failed");
        csrf = principal.get("csrf").asString();
        return post("/api/v1/projects", Map.of("name", "Quality benchmark")).get("id").asLong();
    }

    KnowledgeService.Answer ask(long project, String question, List<Long> ids, boolean compare) throws Exception {
        var result = post("/api/v1/projects/" + project + "/questions",
                Map.of("documents", ids, "question", question, "compare", compare));
        System.out.println(question + " -> " + result.get("outcome").asString());
        return json.treeToValue(result, KnowledgeService.Answer.class);
    }

    long upload(String label, byte[] pdf) throws Exception {
        String boundary = UUID.randomUUID().toString();
        String header = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + label + ".pdf\"\r\nContent-Type: application/pdf\r\n\r\n";
        var body = new java.io.ByteArrayOutputStream();
        body.write(header.getBytes(UTF_8));
        body.write(pdf);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(UTF_8));
        var result = send("/api/v1/documents", "multipart/form-data; boundary=" + boundary, body.toByteArray());
        if (!"INDEXED".equals(result.get("status").asString())) throw new IllegalStateException("Index unavailable");
        return result.get("id").asLong();
    }

    private JsonNode session() throws Exception {
        return send("/api/v1/session", null, null);
    }

    private JsonNode post(String path, Object data) throws Exception {
        return send(path, "application/json", json.writeValueAsBytes(data));
    }

    private JsonNode send(String path, String type, byte[] bytes) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofMinutes(path.equals("/api/v1/documents") ? 10 : 3));
        if (bytes != null) request.header("X-CSRF-TOKEN", csrf).header("Content-Type", type)
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes));
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (path.equals("/login") && response.statusCode() == 302) return null;
        if (response.statusCode() / 100 != 2) throw new IllegalStateException(path + " HTTP " + response.statusCode());
        return json.readTree(response.body());
    }
}
