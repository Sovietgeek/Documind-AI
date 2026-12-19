package com.documind.sources;

import com.documind.sources.RouteExtractor.Route;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

class ApiContractTest {
    private final RouteExtractor extractor = new RouteExtractor();

    record Entry(Path file, Route route) {
        String location() {
            return file + ":" + route.firstLine();
        }

        String endpoint() {
            return route.verb() + " " + route.path();
        }
    }

    private List<Entry> scan(Path root, String suffix) throws IOException {
        List<Entry> entries = new ArrayList<>();
        try (var files = Files.walk(root)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(suffix)).sorted().toList()) {
                String text = Files.readString(file);
                try {
                    var routes = suffix.equals(".java") ? extractor.javaRoutes(text) : extractor.markdown(text);
                    routes.forEach(route -> entries.add(new Entry(file, route)));
                } catch (IllegalArgumentException error) {
                    throw new IOException("Cannot extract routes from " + file, error);
                }
            }
        }
        return entries;
    }

    @Test
    void guidesMatchSpringControllers() throws IOException {
        var guides = scan(Path.of("docs"), "-api.md");
        var handlers = scan(Path.of("src/main/java"), ".java");
        assertThat(check(guides, handlers)).as("API documentation findings").isEmpty();
    }

    private List<String> check(List<Entry> guides, List<Entry> handlers) {
        List<String> findings = new ArrayList<>();
        if (handlers.isEmpty()) findings.add("No mapped handlers found");
        var claims = index(guides, findings);
        var code = index(handlers, findings);
        code.forEach((name, handler) -> {
            var claim = claims.remove(name);
            String source = name + " at " + handler.location();
            if (handler.route().issue() != null) {
                findings.add(source + " requires review: " + handler.route().issue());
            } else if (claim == null) {
                findings.add(source + " missing documentation for " + handler.endpoint());
            } else if (!claim.endpoint().equals(handler.endpoint())) {
                findings.add(source + " declares " + handler.endpoint()
                        + " but " + claim.location() + " says " + claim.endpoint());
            }
        });
        claims.forEach((name, entry) -> findings.add(name + " at " + entry.location() + " has no handler"));
        return findings;
    }

    private Map<String, Entry> index(List<Entry> entries, List<String> findings) {
        Map<String, Entry> indexed = new TreeMap<>();
        for (var entry : entries) {
            String name = entry.route().label();
            var previous = indexed.putIfAbsent(name, entry);
            if (previous != null) {
                findings.add("Duplicate " + name + " at " + previous.location() + " and " + entry.location());
            }
        }
        return indexed;
    }

    private Entry handler(String pkg, String path) {
        String source = "package " + pkg + "; @RestController class Sample {"
                + "@GetMapping(" + path + ") void read() {} }";
        return new Entry(Path.of(pkg + ".java"), extractor.javaRoutes(source).getFirst());
    }

    private Entry claim(String pkg, String endpoint) {
        String text = "## " + pkg + ".Sample.read()\n" + endpoint;
        return new Entry(Path.of(pkg + "-api.md"), extractor.markdown(text).getFirst());
    }

    @Test
    void matchesByQualifiedSignatureAcrossPackagesRegardlessOfOrder() {
        var guides = List.of(claim("a", "GET /one"), claim("b", "GET /two"));
        var code = List.of(handler("b", "\"/two\""), handler("a", "\"/one\""));
        assertThat(check(guides, code)).isEmpty();
    }

    @Test
    void reportsAllMismatchesWithBothLocations() {
        var guides = List.of(claim("a", "GET /old"), claim("b", "POST /two"));
        var code = List.of(handler("a", "\"/one\""), handler("b", "\"/two\""));
        assertThat(check(guides, code)).containsExactly(
                "a.Sample.read() at a.java:1 declares GET /one but a-api.md:2 says GET /old",
                "b.Sample.read() at b.java:1 declares GET /two but b-api.md:2 says POST /two");
    }

    @Test
    void detectsDeletedAndUndocumentedHandlersEvenWhenPathsMatch() {
        var findings = check(List.of(claim("a", "GET /one")), List.of(handler("b", "\"/one\"")));
        assertThat(findings).hasSize(2).anyMatch(s -> s.contains("missing documentation"))
                .anyMatch(s -> s.contains("no handler"));
    }

    @Test
    void rejectsDuplicateClaimsAndHandlers() {
        var claim = claim("a", "GET /one");
        var handler = handler("a", "\"/one\"");
        assertThat(check(List.of(claim, claim), List.of(handler, handler)))
                .hasSize(2).allMatch(s -> s.startsWith("Duplicate"));
    }

    @Test
    void rejectsEmptyScanAndUnsupportedMappings() {
        assertThat(check(List.of(), List.of())).containsExactly("No mapped handlers found");
        assertThat(check(List.of(claim("a", "GET /one")), List.of(handler("a", "DYNAMIC_PATH"))))
                .singleElement().asString().contains("requires review");
    }
}
