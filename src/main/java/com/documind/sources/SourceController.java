package com.documind.sources;

import com.documind.projects.ProjectService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@Profile("!demo")
@RequestMapping("/api/v1/projects/{project}")
public class SourceController {
    private final ProjectService projects;
    private final SnapshotReader reader;
    private final SourceService sources;

    public SourceController(ProjectService projects, SnapshotReader reader, SourceService sources) {
        this.projects = projects;
        this.reader = reader;
        this.sources = sources;
    }

    record Imported(long revisionId) {}

    @PostMapping("/imports")
    public Imported upload(@PathVariable long project, @RequestParam String release,
                           @RequestParam List<MultipartFile> files) {
        projects.get(project);
        if (release.isBlank() || release.length() > 80 || release.codePoints().anyMatch(Character::isISOControl)) {
            throw SnapshotReader.invalid("Enter a release label of 1 to 80 characters.");
        }
        return new Imported(sources.save(project, release.strip(), reader.read(files)));
    }

    @GetMapping("/revisions")
    public List<SourceService.Revision> list(@PathVariable long project) {
        return sources.list(project);
    }

    @GetMapping("/revisions/{revision}")
    public SourceService.Detail detail(@PathVariable long project, @PathVariable long revision) {
        return sources.detail(project, revision);
    }

    @GetMapping("/revisions/{revision}/files/{file}")
    public SourceService.Contents file(@PathVariable long project, @PathVariable long revision,
                                       @PathVariable long file) {
        return sources.file(project, revision, file);
    }
}
