package com.documind.knowledge;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;

/** No labels are sent to the server. Preserve raw responses locally for independent grading. */
@EnabledIfSystemProperty(named = "quality.field", matches = "true")
class FieldBenchmarkTest {
    @Test
    void runPublicPdfs() throws Exception {
        var client = new LiveWorkspace();
        long project = client.createProject();
        var ids = new LinkedHashMap<String, Long>();
        var answers = new LinkedHashMap<String, KnowledgeService.Answer>();
        var json = JsonMapper.builder().build();
        boolean fresh = Boolean.getBoolean("quality.fresh");
        boolean holdout = Boolean.getBoolean("quality.holdout");
        String suite = fresh ? "fresh" : holdout ? "holdout" : "field";
        boolean original = !fresh && !holdout && !Boolean.getBoolean("quality.after");
        Path output = original ? Path.of("target/m9")
                : Path.of(fresh || Boolean.getBoolean("quality.m11") ? "target/m11" : "target/m10", Boolean.getBoolean("quality.before") ? "before" : "after");
        Files.createDirectories(output);
        for (String line : Files.readAllLines(Path.of("checks", suite + "-cases.tsv")).stream().skip(1).toList()) {
            String[] fields = line.split("\\t");
            String file = fields[1];
            if (!ids.containsKey(file)) {
                byte[] bytes = Files.readAllBytes(Path.of("target/m9", file + ".pdf"));
                ids.put(file, client.upload(file, bytes));
            }
            answers.put(fields[0], client.ask(project, fields[3], List.of(ids.get(file)), false));
            Files.writeString(output.resolve(original ? "answers.json" : suite + ".json"), json.writeValueAsString(answers));
        }
    }
}
