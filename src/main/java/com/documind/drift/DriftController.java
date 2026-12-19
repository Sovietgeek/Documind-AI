package com.documind.drift;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("!demo")
@RequestMapping("/api/v1/projects/{project}/drift")
public class DriftController {
    record Pair(long revision, long guideId, long codeId) {}
    record Review(long revision, String decision, String reason) {}
    record Snapshot(long revision) {}
    record Saved(boolean saved) {}

    private final DriftService drift;

    public DriftController(DriftService drift) {
        this.drift = drift;
    }

    @GetMapping
    public List<DriftService.Check> history(@PathVariable long project) {
        return drift.history(project);
    }

    @PostMapping("/bindings")
    public Saved bind(@PathVariable long project, @RequestBody Pair pair) {
        drift.bind(project, pair.revision(), pair.guideId(), pair.codeId());
        return new Saved(true);
    }

    @PostMapping("/checks/{id}/reviews")
    public Saved review(@PathVariable long project, @PathVariable long id, @RequestBody Review review) {
        drift.review(project, review.revision(), id, review.decision(), review.reason());
        return new Saved(true);
    }

    @PostMapping("/bindings/{id}/retire")
    public Saved retire(@PathVariable long project, @PathVariable long id, @RequestBody Snapshot request) {
        drift.retire(project, request.revision(), id);
        return new Saved(true);
    }
}
