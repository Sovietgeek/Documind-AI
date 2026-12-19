package com.documind.sources;

import com.documind.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.*;

class SnapshotReaderTest {
    private final RouteExtractor extractor = new RouteExtractor();
    private final SnapshotReader reader = new SnapshotReader(extractor);

    @Test
    void nestedControllerKeepsSignatureAndSpans() {
        var routes = extractor.javaRoutes("""
                package demo;
                class Outer {
                  @RestController @RequestMapping(path="api/")
                  class Users {
                    @GetMapping("/users/{id}/")
                    String find(long id) { return ""; }
                    @RequestMapping(value="/new", method=RequestMethod.POST)
                    void create() {}
                  }
                }
                """);
        assertThat(routes.getFirst()).isEqualTo(new RouteExtractor.Route("CODE",
                "demo.Outer.Users.find(long)", "GET", "/api/users/{id}/", 3, 6, null));
        assertThat(routes.getLast().verb()).isEqualTo("POST");
    }

    @Test
    void ambiguousAndDynamicPathsAreReported() {
        var routes = extractor.javaRoutes("""
                @Controller class C {
                    @PostMapping(PATH) void one() {}
                    @GetMapping({"/a","/b"}) void two() {}
                    @RequestMapping void three() {}
                    @GetMapping @PutMapping void four() {}
                }
                """);
        assertThat(routes).hasSize(4).allMatch(r -> r.issue() != null && r.path() == null);
    }

    @Test
    void claimsRetainHeadingAndLine() {
        var claims = extractor.markdown("# Accounts\n\nPOST /users\n");
        assertThat(claims).containsExactly(new RouteExtractor.Route("GUIDE",
                "Accounts", "POST", "/users", 3, 3, null));
    }

    @Test
    void zipAndLooseInputsShareIdentityAndReportBrokenFiles() throws Exception {
        var zip = new ByteArrayOutputStream();
        try (var out = new ZipOutputStream(zip)) {
            out.putNextEntry(new ZipEntry("broken.java"));
            out.write("class {".getBytes(StandardCharsets.UTF_8));
            out.putNextEntry(new ZipEntry("README.md"));
            out.write("GET /users".getBytes(StandardCharsets.UTF_8));
        }
        var snapshot = reader.read(List.of(new MockMultipartFile("files", "src.zip", null, zip.toByteArray())));
        var loose = reader.read(List.of(file("README.md", "GET /users"), file("broken.java", "class {")));
        assertThat(snapshot).isEqualTo(loose);
        assertThat(snapshot.files().getLast().issue()).isNotBlank();
    }

    @Test
    void rejectsUnsafeNamesAndDuplicatePaths() {
        for (var path : List.of("../Secret.java", "a/../b.md", "src.zip.zip.md/../x.md", "/foo.java", "x.jar")) {
            assertThatThrownBy(() -> reader.read(List.of(file(path, "x")))).isInstanceOf(ApiException.class);
        }
        var item = file("guide.md", "GET /");
        assertThatThrownBy(() -> reader.read(List.of(item, item))).isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsExcessiveEvidenceAndOversizedSources() {
        var routes = file("guide.md", "GET /items\n".repeat(2001));
        var large = file("guide.md", "x".repeat(SnapshotReader.MIB + 1));
        for (var entry : List.of(routes, large)) {
            assertThatThrownBy(() -> reader.read(List.of(entry))).isInstanceOf(ApiException.class);
        }
    }

    private MockMultipartFile file(String name, String text) {
        return new MockMultipartFile("files", name, null, text.getBytes(StandardCharsets.UTF_8));
    }
}
