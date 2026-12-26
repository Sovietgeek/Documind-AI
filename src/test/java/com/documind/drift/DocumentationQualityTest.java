package com.documind.drift;

import com.documind.sources.SourceService.Detail;
import com.documind.sources.SourceService.Evidence;
import com.documind.sources.SourceService.Source;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentationQualityTest {
    private Evidence route(long id, String kind, String verb, String path) {
        return new Evidence(id, kind.equals("CODE") ? 1 : 2, kind, "Example", verb, path, 7, 7, null);
    }

    private Detail snapshot(Evidence... evidence) {
        return new Detail(List.of(new Source(1, "A.java", null), new Source(2, "README.md", null)),
                List.of(evidence), List.of());
    }

    @Test
    void keepsSeparateDenominatorsAndPreservesDuplicateLocations() {
        var data = snapshot(route(1, "CODE", "GET", "/items"), route(2, "CODE", "GET", "/items"),
                route(3, "CODE", "POST", "/items"), route(4, "GUIDE", "GET", "/items"),
                route(5, "GUIDE", "GET", "/Items"), route(6, "GUIDE", "GET", "/Items"),
                route(7, "GUIDE", "GET", "/items/"));
        var report = DocumentationQuality.measure(1, data, List.of());
        assertThat(report.endpoints()).isEqualTo(new DocumentationQuality.Coverage(1, 2, 50.0));
        assertThat(report.guideRoutes().total()).isEqualTo(3);
        assertThat(report.guideRoutes().percent()).isEqualTo(100.0 / 3);
        assertThat(report.gaps()).extracting(DocumentationQuality.Gap::route)
                .containsExactly("POST /items", "GET /Items", "GET /items/");
        assertThat(report.gaps().get(1).locations()).hasSize(2);
    }

    @Test
    void neverAwardsAnEmptyOrPartialScanFullCoverage() {
        assertThat(DocumentationQuality.measure(1, snapshot(), List.of()).endpoints().percent()).isNull();
        var valid = snapshot(route(1, "CODE", "GET", "/a"), route(2, "GUIDE", "GET", "/a"));
        var files = List.of(valid.files().getFirst(), valid.files().getLast(), new Source(3, "Bad.java", "Parse error"));
        var report = DocumentationQuality.measure(1, new Detail(files, valid.routes(), List.of()), List.of());
        assertThat(report.endpoints().matched()).isOne();
        assertThat(report.endpoints().percent()).isNull();
        assertThat(report.guideRoutes().percent()).isNull();
        assertThat(report.issues()).hasSize(1);
    }

    @Test
    void unsupportedMappingIsAnIssueNotAnEndpoint() {
        var invalid = new Evidence(1, 1, "CODE", "A", null, null, 3, 5, "Dynamic path");
        var report = DocumentationQuality.measure(1, snapshot(invalid), List.of());
        assertThat(report.issues()).containsExactly(new DocumentationQuality.Issue("A.java", 3, "Dynamic path"));
        assertThat(report.endpoints().total()).isZero();
        assertThat(report.gaps()).isEmpty();
    }

    private DriftService.Check check(long revision, String state, boolean retired) {
        return new DriftService.Check(1, 1, revision, "Add", "A.add()", 1L, 2L, "PATH", state,
                null, null, null, retired);
    }

    @Test
    void dismissalsDoNotChangeCoverageAndRetiredPairsDoNotInflateTotals() {
        var data = snapshot(route(1, "GUIDE", "GET", "/alias"), route(2, "CODE", "GET", "/actual"));
        var report = DocumentationQuality.measure(2, data, List.of(check(1, "CONFIRMED", false),
                check(2, "NEEDS_REVIEW", true), check(2, "DISMISSED", false)));
        assertThat(report.reviews()).isEqualTo(new DocumentationQuality.Reviews(1, 0, 0, 0, 1, 0, 0));
        assertThat(report.endpoints().percent()).isZero();
        assertThat(report.gaps()).hasSize(2);
    }
}
