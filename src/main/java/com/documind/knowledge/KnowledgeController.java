package com.documind.knowledge;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("!demo")
@RequestMapping("/api/v1/projects/{project}")
public class KnowledgeController {
    private final KnowledgeService knowledge;
    private final DriftDrafts drafts;

    KnowledgeController(KnowledgeService knowledge, DriftDrafts drafts) {
        this.knowledge = knowledge;
        this.drafts = drafts;
    }

    @PostMapping("/questions")
    public KnowledgeService.Answer ask(@PathVariable long project, @RequestBody KnowledgeService.Question request) {
        return knowledge.ask(project, request);
    }

    @GetMapping("/questions")
    public List<KnowledgeService.Answer> history(@PathVariable long project) {
        return knowledge.history(project);
    }

    @PostMapping("/drift/checks/{check}/draft")
    public DriftDrafts.Draft draft(@PathVariable long project, @PathVariable long check) {
        return drafts.suggest(project, check);
    }
}
