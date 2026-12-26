package com.documind.knowledge;

import com.documind.support.SamplePdfFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;


/** Opt-in black-box run against the accounts server. Only generated PDFs and a disposable login are used. */
class QualityBenchmarkTest {
    private final JsonMapper json = JsonMapper.builder().build();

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
        var workspace = new LiveWorkspace();
        long project = workspace.createProject();
        long first = workspace.upload("A", SamplePdfFactory.createPdf(CASES.stream().map(Pair::first).toArray(String[]::new)));
        long second = workspace.upload("B", SamplePdfFactory.createPdf(CASES.reversed().stream().map(Pair::second).toArray(String[]::new)));

        var answers = new LinkedHashMap<String, KnowledgeService.Answer>();
        for (Pair pair : CASES) {
            answers.put(pair.question(), workspace.ask(project, pair.question(), List.of(first), false));
            answers.put(pair.topic(), workspace.ask(project, pair.topic(), List.of(first, second), true));
        }
        for (String question : ABSENT) answers.put(question, workspace.ask(project, question, List.of(first), false));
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

}
