package com.documind.drift;

import com.documind.sources.SourceService.Evidence;
import com.documind.util.Hashing;

import java.nio.charset.StandardCharsets;
import java.util.List;

final class RouteComparator {
    record Previous(String state, String fingerprint) {}
    record Result(String outcome, String state, String fingerprint) {}

    static Result compare(Evidence guide, Evidence code, boolean partial, Previous previous) {
        if (partial || guide == null || code == null || guide.issue() != null || code.issue() != null) {
            return new Result(partial ? "PARTIAL_IMPORT" : "UNRESOLVED_PAIR", "UNKNOWN", null);
        }
        boolean sameVerb = guide.verb().equals(code.verb());
        boolean samePath = guide.path().equals(code.path());
        if (!samePath && List.of(guide.path(), code.path()).stream()
                .anyMatch(path -> path.contains("{") || path.contains("*") || path.contains("?"))) {
            return new Result("PATH_PATTERN", "UNKNOWN", null);
        }
        if (sameVerb && samePath) {
            boolean fixed = previous != null && !previous.state().equals("MATCHED");
            return new Result("MATCH", fixed ? "FIXED" : "MATCHED", null);
        }
        String outcome = sameVerb ? "PATH" : samePath ? "METHOD" : "METHOD_AND_PATH";
        String fingerprint = Hashing.sha256Hex(String.join("\0", "v1", guide.verb(), guide.path(),
                code.verb(), code.path()).getBytes(StandardCharsets.UTF_8));
        String state = previous != null && fingerprint.equals(previous.fingerprint())
                ? previous.state() : "NEEDS_REVIEW";
        return new Result(outcome, state, fingerprint);
    }

    private RouteComparator() {}
}
