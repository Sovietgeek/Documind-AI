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
        for (String line : Files.readAllLines(Path.of("checks/field-cases.tsv")).stream().skip(1).toList()) {
            String[] fields = line.split("\\t");
            String file = fields[1];
            if (!ids.containsKey(file)) {
                byte[] bytes = Files.readAllBytes(Path.of("target/m9", file + ".pdf"));
                ids.put(file, client.upload(file, bytes));
            }
            answers.put(fields[0], client.ask(project, fields[3], List.of(ids.get(file)), false));
            Files.writeString(Path.of("target/m9/answers.json"), json.writeValueAsString(answers));
        }
    }
}
