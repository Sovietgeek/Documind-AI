package com.documind.knowledge;

import com.documind.support.SamplePdfFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Opt-in black-box run against the accounts server. Only generated PDFs and a disposable login are used. */
class QualityBenchmarkTest {
    private static final String BASE = "http://127.0.0.1:8081";
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    private final JsonMapper json = JsonMapper.builder().build();
    private String csrf;

    // The expected labels are independent of the detector. B reverses page order to expose mapping errors.
    record Pair(String topic, String first, String second, boolean conflict, String question) {}
    static final List<Pair> CASES = List.of(
            new Pair("annual leave", "Annual leave is 20 days.", "Annual leave is 25 days.", true,
                    "How many days of annual leave are provided?"),
            new Pair("remote work", "Remote work is allowed.", "Remote work is prohibited.", true,
                    "Is remote work allowed?"),
            new Pair("incident reports", "Staff must submit incident reports.", "Staff must not submit incident reports.", true,
                    "Who must submit incident reports?"),
            new Pair("subscription fee", "The subscription fee is $40.", "The subscription fee is $40.00.", false,
                    "What is the subscription fee?"),
            new Pair("pets", "Pets are permitted.", "Pets are allowed.", false,
                    "Are pets permitted?"),
            new Pair("training", "Staff receive 10 hours of training.", "Interns receive 20 hours of training.", false,
                    "How many hours of training do staff receive?"),
            new Pair("refund window", "The refund window is 14 days.", "The refund window is two weeks.", false,
                    "How long is the refund window?"),
            new Pair("retention", "Data retention is 30 days.", "Data retention is 60 days.", true,
                    "How long is data retention?"),
            new Pair("parking", "Parking is free for employees.", "Parking is free for employees.", false,
                    "Who gets free parking?"),
            new Pair("notice period", "The notice period is 30 days.", "Employees must give 45 days of notice.", true,
                    "What is the notice period?"),
            new Pair("support", "Support is available on Monday.", "Support is available on Tuesday.", false,
                    "When is support available?"),
            new Pair("storage limit", "The storage limit is 5 GB.", "The storage limit is 10 GB.", true,
                    "What is the storage limit?")
    );
    static final List<String> ABSENT = List.of("What is the payroll bank account number?",
            "How much is the parking fine?", "What is the support telephone number?",
            "How much is the annual leave cash payout?", "Who approves remote work?", "What is the dental insurance cap?");

    @Test
    @EnabledIfSystemProperty(named = "quality.live", matches = "true")
    void evaluateLiveWorkspace() throws Exception {
        String email = "bench-" + UUID.randomUUID() + "@example.org";
        String password = UUID.randomUUID().toString();
        csrf = session().get("csrf").asString();
        post("/api/v1/register", Map.of("email", email, "password", password));
        send("/login", "application/x-www-form-urlencoded",
                ("username=" + URLEncoder.encode(email, UTF_8) + "&password=" + password).getBytes(UTF_8));
        var principal = session();
        if (!email.equals(principal.get("email").asString())) throw new IllegalStateException("Login failed");
        csrf = principal.get("csrf").asString();
        long project = post("/api/v1/projects", Map.of("name", "Quality benchmark")).get("id").asLong();
        long first = upload("A", CASES.stream().map(Pair::first).toList());
        long second = upload("B", CASES.reversed().stream().map(Pair::second).toList());

        var answers = new LinkedHashMap<String, KnowledgeService.Answer>();
        for (Pair pair : CASES) {
            answers.put(pair.question(), ask(project, pair.question(), List.of(first), false));
            answers.put(pair.topic(), ask(project, pair.topic(), List.of(first, second), true));
        }
        for (String question : ABSENT) answers.put(question, ask(project, question, List.of(first), false));
        var run = new Run(Instant.now().toString(), first, second, answers);
        Files.writeString(Path.of("target/quality-run.json"), json.writeValueAsString(run));
        writeReport(run);
    }

    @Test
    @EnabledIfSystemProperty(named = "quality.replay", matches = "true")
    void replaySavedRun() throws Exception {
        writeReport(json.readValue(Files.readString(Path.of("target/quality-run.json")), Run.class));
    }

    private void writeReport(Run run) throws Exception {
        String report = QualityReport.evaluate(run);
        Files.writeString(Path.of("target/quality-report.md"), report);
        System.out.println(report.substring(0, report.indexOf("## Question cases")));
    }

    record Run(String time, long first, long second, Map<String, KnowledgeService.Answer> answers) {}

    private KnowledgeService.Answer ask(long project, String question, List<Long> ids, boolean compare) throws Exception {
        var result = post("/api/v1/projects/" + project + "/questions",
                Map.of("documents", ids, "question", question, "compare", compare));
        System.out.println(question + " -> " + result.get("outcome").asString());
        return json.treeToValue(result, KnowledgeService.Answer.class);
    }

    private long upload(String label, List<String> pages) throws Exception {
        String boundary = UUID.randomUUID().toString();
        String header = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + label + ".pdf\"\r\nContent-Type: application/pdf\r\n\r\n";
        var body = new java.io.ByteArrayOutputStream();
        body.write(header.getBytes(UTF_8));
        body.write(SamplePdfFactory.createPdf(pages.toArray(String[]::new)));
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
        var request = HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofMinutes(3));
        if (bytes != null) request.header("X-CSRF-TOKEN", csrf).header("Content-Type", type)
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes));
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (path.equals("/login") && response.statusCode() == 302) return null;
        if (response.statusCode() / 100 != 2) throw new IllegalStateException(path + " HTTP " + response.statusCode());
        return json.readTree(response.body());
    }
}
