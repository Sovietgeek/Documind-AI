package com.documind.knowledge;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@Profile("!demo")
@RequestMapping("/api/v1/projects/{project}")
public class KnowledgeController {
    private final KnowledgeService knowledge;
    private final DriftDrafts drafts;

    private final ConversationMemory memory;
    private final PdfVersions versions;

    KnowledgeController(KnowledgeService knowledge, DriftDrafts drafts, ConversationMemory memory, PdfVersions versions) {
        this.versions = versions;
        this.memory = memory;
        this.knowledge = knowledge;
        this.drafts = drafts;
    }

    @GetMapping("/versions")
    public List<PdfVersions.Update> versions(@PathVariable long project) {
        return versions.list(project);
    }

    @PostMapping("/versions")
    public List<PdfVersions.Review> publish(@PathVariable long project, @RequestBody PdfVersions.Update update) {
        return versions.publish(project, update);
    }

    @GetMapping("/versions/{current}")
    public List<PdfVersions.Review> report(@PathVariable long project, @PathVariable long current) {
        return versions.report(project, current);
    }

    @PostMapping("/questions")
    public KnowledgeService.Answer ask(@PathVariable long project, @RequestBody KnowledgeService.Question request) {
        return knowledge.ask(project, request);
    }

    @GetMapping("/questions")
    public List<KnowledgeService.Answer> history(@PathVariable long project) {
        return knowledge.history(project);
    }

    @GetMapping("/threads")
    public List<ConversationMemory.Summary> threads(@PathVariable long project) {
        return memory.recent(project);
    }

    @GetMapping("/threads/{thread}")
    public List<KnowledgeService.Answer> thread(@PathVariable long project, @PathVariable UUID thread) {
        return memory.open(project, thread);
    }

    @PostMapping("/drift/checks/{check}/draft")
    public DriftDrafts.Draft draft(@PathVariable long project, @PathVariable long check) {
        return drafts.suggest(project, check);
    }
}
