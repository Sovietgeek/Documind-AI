package com.documind.projects;

import com.documind.projects.ProjectService.Project;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("!demo")
@RequestMapping("/api/v1/projects")
public class ProjectController {
    record Create(String name) {}
    record Rename(String name, long generation) {}

    private final ProjectService projects;

    public ProjectController(ProjectService projects) {
        this.projects = projects;
    }

    @GetMapping
    public List<Project> list() {
        return projects.list();
    }

    @GetMapping("/{id}")
    public Project get(@PathVariable long id) {
        return projects.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Project create(@RequestBody Create request) {
        return projects.create(request.name());
    }

    @PostMapping("/{id}/rename")
    public Project rename(@PathVariable long id, @RequestBody Rename request) {
        return projects.rename(id, request.name(), request.generation());
    }
}
