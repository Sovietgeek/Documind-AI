package com.documind.evaluation;

import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;

@RestController
@Profile("!demo")
class EvaluationController {
    private final List<AtlasBenchmark.Run> reports;

    EvaluationController(ObjectMapper mapper) throws IOException {
        reports = List.of(load(mapper, "M4", "m4"), load(mapper, "M5", "m5"),
                load(mapper, "M8.3", "atlas"));
    }

    private AtlasBenchmark.Run load(ObjectMapper mapper, String version, String fixture) throws IOException {
        var resource = new ClassPathResource("benchmark/" + fixture + ".json");
        try (var input = resource.getInputStream()) {
            var cases = mapper.readValue(input, AtlasBenchmark.Sample[].class);
            return AtlasBenchmark.summarize(version, List.of(cases));
        }
    }

    @GetMapping("/api/v1/evaluations")
    List<AtlasBenchmark.Run> reports() {
        return reports;
    }
}
