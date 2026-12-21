package com.documind.drift;

import com.documind.sources.SourceService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("!demo")
class QualityController {
    private final SourceService sources;
    private final DriftService drift;

    QualityController(SourceService sources, DriftService drift) {
        this.sources = sources;
        this.drift = drift;
    }

    @GetMapping("/api/v1/projects/{project}/revisions/{revision}/quality")
    DocumentationQuality.Report quality(@PathVariable long project, @PathVariable long revision) {
        var snapshot = sources.detail(project, revision);
        return DocumentationQuality.measure(revision, snapshot, drift.history(project));
    }
}
