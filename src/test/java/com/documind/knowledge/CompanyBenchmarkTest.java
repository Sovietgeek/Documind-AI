package com.documind.knowledge;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Run the frozen questions against original single-document uploads, including unreadable PDFs. */
@EnabledIfSystemProperty(named = "quality.company", matches = "true")
class CompanyBenchmarkTest {
    @Test
    void evaluateCompanies() throws Exception {
        boolean independent = Boolean.getBoolean("quality.independent");
        String suite = Boolean.getBoolean("quality.holdback") ? "holdback"
                : Boolean.getBoolean("quality.transfer") ? "transfer"
                : Boolean.getBoolean("quality.blind") ? "blind" : independent ? "independent" : "company";
        Path root = Path.of(suite.equals("company") ? "target/m12" : "target/m14");
        var client = new LiveWorkspace();
        long project = client.createProject();
        var json = JsonMapper.builder().build();
        var results = new LinkedHashMap<String, Object>();
        var questions = Files.readAllLines(Path.of("checks/" + suite + "-cases.tsv"));
        for (String row : Files.readAllLines(Path.of("checks/" + suite + "-sources.tsv")).stream().skip(1).toList()) {
            String[] source = row.split("\t");
            String file = source[0];
            byte[] pdf = Files.readAllBytes(root.resolve(file + ".pdf"));
            assertEquals(source[1], HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(pdf)));
            Long id = null;
            String failure = "";
            try {
                id = client.upload(file, pdf);
            } catch (IllegalStateException e) {
                // Record rejected uploads once and retain every affected question in the denominator.
                failure = e.getMessage();
                System.out.println(file + " " + failure);
            }
            for (String line : questions) {
                String[] fields = line.split("\t");
                if (!file.equals(fields[1])) continue;
                results.put(fields[0], id == null ? Map.of("uploadError", failure)
                        : client.ask(project, fields[3], List.of(id), false));
                Files.writeString(root.resolve(suite + (Boolean.getBoolean("quality.baseline") ? "-before.json" : "-answers.json")), json.writeValueAsString(results));
            }
        }
        assertEquals(questions.size() - 1, results.size());
    }
}
