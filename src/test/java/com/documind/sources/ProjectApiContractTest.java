package com.documind.sources;

import com.documind.sources.RouteExtractor.Route;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProjectApiContractTest {
    private static final Path GUIDE = Path.of("docs/projects-api.md");
    private static final Path CONTROLLER = Path.of(
            "src/main/java/com/documind/projects/ProjectController.java");
    private final RouteExtractor extractor = new RouteExtractor();

    @Test
    void projectsGuideMatchesController() throws IOException {
        verify(Files.readString(GUIDE), Files.readString(CONTROLLER));
    }

    private void verify(String guide, String source) {
        var claims = index(extractor.markdown(guide), GUIDE);
        var handlers = index(extractor.javaRoutes(source), CONTROLLER);
        assertThat(handlers).as("No mapped handlers in %s", CONTROLLER).isNotEmpty();
        assertThat(claims.keySet()).as("Document each handler once in %s", GUIDE)
                .containsExactlyInAnyOrderElementsOf(handlers.keySet());
        handlers.forEach((name, code) -> {
            var claim = claims.get(name);
            assertThat(code.issue()).as("%s at %s:%d", name, CONTROLLER, code.firstLine()).isNull();
            assertThat(claim.verb() + " " + claim.path())
                    .as("%s at %s:%d compared with %s:%d", name, GUIDE, claim.firstLine(),
                            CONTROLLER, code.firstLine())
                    .isEqualTo(code.verb() + " " + code.path());
        });
    }

    private Map<String, Route> index(Iterable<Route> routes, Path file) {
        Map<String, Route> indexed = new LinkedHashMap<>();
        for (var route : routes) {
            String name = route.label().replaceFirst("^com\\.documind\\.projects\\.", "");
            var previous = indexed.putIfAbsent(name, route);
            assertThat(previous).as("Duplicate %s at %s:%d", name, file, route.firstLine()).isNull();
        }
        return indexed;
    }

    private static final String EXAMPLE = """
            @RestController class Sample {
                @GetMapping("/current") void read() {}
            }
            """;
    private static final String ENTRY = "## Sample.read()\nGET /current\n";

    @Test
    void reportsStaleGuideAndProposedRoute() {
        assertThatThrownBy(() -> verify(ENTRY.replace("/current", "/old"), EXAMPLE))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("GET /old").hasMessageContaining("GET /current")
                .hasMessageContaining("projects-api.md:2");
    }

    @Test
    void rejectsDuplicateClaims() {
        assertThatThrownBy(() -> verify(ENTRY + ENTRY, EXAMPLE))
                .isInstanceOf(AssertionError.class).hasMessageContaining("Duplicate");
    }

    @Test
    void rejectsMissingClaimAndEmptyController() {
        assertThatThrownBy(() -> verify("", EXAMPLE)).isInstanceOf(AssertionError.class)
                .hasMessageContaining("Sample.read()");
        assertThatThrownBy(() -> verify("", "class Empty {}")).isInstanceOf(AssertionError.class)
                .hasMessageContaining("No mapped handlers");
    }
}
