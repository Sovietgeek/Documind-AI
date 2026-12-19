package com.documind.sources;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@Profile("!demo")
@RequestMapping("/api/v1/projects/{project}/imports/jobs")
class ImportController {
    private final ImportQueue queue;

    ImportController(ImportQueue queue) {
        this.queue = queue;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    ImportQueue.Status enqueue(@PathVariable long project, @RequestParam String release,
                               @RequestParam List<MultipartFile> files) {
        return queue.enqueue(project, release, files);
    }

    @PostMapping("/github")
    @ResponseStatus(HttpStatus.ACCEPTED)
    ImportQueue.Status github(@PathVariable long project, @RequestParam String repository) {
        return queue.enqueueGitHub(project, repository);
    }

    @GetMapping
    ImportQueue.Status latest(@PathVariable long project) {
        return queue.latest(project);
    }
}
