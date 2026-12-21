package com.documind.drift;

import com.documind.sources.SourceService.Detail;
import com.documind.sources.SourceService.Evidence;
import com.documind.sources.SourceService.Source;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Literal route coverage and reviewer decisions are independent measurements. */
final class DocumentationQuality {
    record Location(long evidenceId, String file, int line) {}
    record Gap(String kind, String route, List<Location> locations) {}
    record Issue(String file, Integer line, String reason) {}
    record Coverage(int matched, int total, Double percent) {}
    record Reviews(int pairs, int confirmed, int pending, int unresolved, int dismissed, int fixed, int matched) {}
    record Report(long revision, Coverage endpoints, Coverage guideRoutes, Reviews reviews,
                  List<Gap> gaps, List<Issue> issues) {}

    static Report measure(long revision, Detail detail, List<DriftService.Check> history) {
        Map<Long, String> paths = detail.files().stream().collect(Collectors.toMap(Source::id, Source::path));
        List<Issue> issues = new ArrayList<>();
        for (var file : detail.files()) {
            if (file.issue() != null) issues.add(new Issue(file.path(), null, file.issue()));
        }

        Map<String, List<Location>> handlers = new TreeMap<>();
        Map<String, List<Location>> guides = new TreeMap<>();
        for (Evidence row : detail.routes()) {
            String file = paths.get(row.fileId());
            if (row.issue() != null || row.verb() == null || row.path() == null) {
                issues.add(new Issue(file, row.firstLine(), row.issue() == null ? "Missing route" : row.issue()));
                continue;
            }
            var routes = row.kind().equals("CODE") ? handlers : guides;
            String key = row.verb() + " " + row.path();
            routes.computeIfAbsent(key, ignored -> new ArrayList<>())
                    .add(new Location(row.id(), file, row.firstLine()));
        }

        List<Gap> gaps = new ArrayList<>();
        handlers.forEach((route, locations) -> {
            if (!guides.containsKey(route)) gaps.add(new Gap("CODE", route, locations));
        });
        guides.forEach((route, locations) -> {
            if (!handlers.containsKey(route)) gaps.add(new Gap("GUIDE", route, locations));
        });
        int matched = (int) handlers.keySet().stream().filter(guides::containsKey).count();
        return new Report(revision, coverage(matched, handlers.size(), issues.isEmpty()),
                coverage(matched, guides.size(), issues.isEmpty()), reviews(revision, history), gaps, issues);
    }

    private static Coverage coverage(int matched, int total, boolean complete) {
        Double percent = !complete || total == 0 ? null : 100.0 * matched / total;
        return new Coverage(matched, total, percent);
    }

    private static Reviews reviews(long revision, List<DriftService.Check> history) {
        var states = history.stream().filter(row -> row.revisionId() == revision && !row.retired())
                .map(DriftService.Check::state).toList();
        var counts = states.stream().collect(Collectors.groupingBy(state -> state, Collectors.summingInt(s -> 1)));
        return new Reviews(states.size(), counts.getOrDefault("CONFIRMED", 0), counts.getOrDefault("NEEDS_REVIEW", 0),
                counts.getOrDefault("UNKNOWN", 0), counts.getOrDefault("DISMISSED", 0),
                counts.getOrDefault("FIXED", 0), counts.getOrDefault("MATCHED", 0));
    }

    private DocumentationQuality() {}
}
