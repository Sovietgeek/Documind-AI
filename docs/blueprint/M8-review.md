# M8 | Reviewing changes before merge

## M8.1 — Changed sources

A reviewer wants to know which files to check first. An unchanged document can still describe an endpoint that changed in this PR, so the full snapshot remains available alongside the narrower comparison.

~~~mermaid
sequenceDiagram
  participant U as Reviewer
  participant J as Spring Boot
  participant G as GitHub
  participant D as MySQL
  U->>J: Import public pull request
  J->>J: Verify project ownership
  J->>G: Fetch head archive and PR metadata
  alt Archive and PR head match
    J->>G: Compare base SHA...head SHA
    J->>J: Validate file count and keep source metadata
  else Head changed or comparison unavailable
    J->>J: Record why comparison is unavailable
  end
  J->>D: Queue snapshot with comparison result
  J->>D: Worker stores evidence and clears raw job payload
  U->>J: Open a saved revision
  J->>D: Read origins for this project and revision
  J-->>U: Changed sources and snapshot review counts
~~~

**Why store the report on the job?** Two PRs can contain identical Java and Markdown yet have different base branches. Deduplicating source content saves storage. Keeping the comparison on the import preserves the context of each PR.

**Why use a three-dot comparison?** Reviewers want the changes since the common ancestor. The merge base can differ from the current tip of the target branch. The panel labels the merge base and provides a link with the two pinned commits.

**What is automatic?** A user starts an import. The server requests change metadata for that public PR and keeps Java and Markdown paths, status and line counts. There are no background webhook subscriptions. No source code executes during import. The change list does not assert that a changed controller caused a particular documentation issue.

**Demo** Import a public PR in a dedicated project. Select a changed source to inspect its saved text, then check a paired operation. Reopen the project to inspect the stored comparison without fetching GitHub again. Older imports need one fresh import for change metadata.

## Next increments

| Milestone | Testable outcome |
|---|---|
| M8.2 Review workspace | Separate change triage, evidence and decision views with keyboard navigation and mobile checks. |
| M8.3 Evaluation dashboard | Show retrieval and answer metrics from versioned evaluation runs with sample counts and failure examples. |
| M8.4 Documentation quality | Report confirmed mismatches, missing evidence and review coverage separately with explicit denominators. |
| M8.5 Release review | Verify project isolation, import limits and deployment settings, then update the resume and interview walkthrough with measured results. |
