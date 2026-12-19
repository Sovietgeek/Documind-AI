package com.documind.drift;

import com.documind.sources.SourceService.Evidence;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static com.documind.drift.RouteComparator.*;

class RouteComparatorTest {
    private Evidence route(String verb, String path) {
        return new Evidence(1, 2, "CODE", "label", verb, path, 3, 4, null);
    }

    @Test
    void detectsMethodAndCaseSensitivePathChanges() {
        var live = route("POST", "/users");
        assertThat(compare(route("GET", "/users"), live, false, null).outcome()).isEqualTo("METHOD");
        assertThat(compare(route("POST", "/Users"), live, false, null).outcome()).isEqualTo("PATH");
        assertThat(compare(route("GET", "/users/"), live, false, null).outcome()).isEqualTo("METHOD_AND_PATH");
        assertThat(compare(live, live, false, null).state()).isEqualTo("MATCHED");
    }

    @Test
    void preservesDismissalUntilEvidenceChangesAndReopensRegression() {
        var guide = route("POST", "/old");
        var live = route("POST", "/new");
        var first = compare(guide, live, false, null);
        var decision = new Previous("DISMISSED", first.fingerprint());
        assertThat(compare(guide, live, false, decision).state()).isEqualTo("DISMISSED");
        assertThat(compare(route("GET", "/old"), live, false, decision).state()).isEqualTo("NEEDS_REVIEW");
        var fixed = compare(live, live, false, decision);
        assertThat(fixed.state()).isEqualTo("FIXED");
        assertThat(compare(guide, live, false, new Previous(fixed.state(), null)).state()).isEqualTo("NEEDS_REVIEW");
    }

    @Test
    void incompleteOrAmbiguousEvidenceCannotCloseAnIssue() {
        var live = route("GET", "/{id}");
        var previous = new Previous("CONFIRMED", "a");
        assertThat(compare(null, live, false, previous).state()).isEqualTo("UNKNOWN");
        assertThat(compare(live, live, true, previous).state()).isEqualTo("UNKNOWN");
        assertThat(compare(route("GET", "/{name}"), live, false, previous).state()).isEqualTo("UNKNOWN");
    }
}
