// Offline scoring. Keep raw PDFs and extracts in target; only derived counts and case notes go in Git.
const fs = require("node:fs");
const assert = require("node:assert/strict");
const { createHash } = require("node:crypto");
const read = (path) => fs.readFileSync(path, "utf8");
const fresh = process.argv.includes("--fresh");
const root =
  fresh || process.argv.includes("--m11") ? "target/m11/" : "target/m10/";
const suite = fresh
  ? "fresh"
  : process.argv.includes("--holdout")
    ? "holdout"
    : "field";
const phase = process.argv.includes("--before") ? "before" : "after";
const legacy = suite === "field" && !process.argv.includes("--after");
const prefix = legacy ? "target/m9/" : root + phase + "/" + suite + "-";
const cases = read("checks/" + suite + "-cases.tsv")
  .trim()
  .split(/\r?\n/)
  .slice(1);
const raw = read(
  legacy ? "target/m9/answers.json" : root + phase + "/" + suite + ".json",
);
const answers = JSON.parse(raw);
const digest = createHash("sha256").update(raw).digest("hex");
const reviewPath = prefix + "review.json";

// A verbatim quotation is not automatically an answer. Review only returned claims against the frozen key.
if (process.argv.includes("--prepare")) {
  const review = { digest, decisions: {} };
  for (const line of cases) {
    const [id, , , question, , gold] = line.split("\t");
    const answer = answers[id];
    assert.ok(answer, "Missing case " + id);
    if (answer.outcome !== "ANSWERED") continue;
    review.decisions[id] = { correct: null, note: "" };
    console.log(
      id,
      question,
      gold,
      answer.claims.map((c) => c.text),
    );
  }
  fs.writeFileSync(reviewPath, JSON.stringify(review, null, 2), { flag: "wx" });
  process.exit(0);
}

const review = JSON.parse(read(reviewPath));
assert.equal(review.digest, digest, "Review the new responses before scoring.");
const results = cases.map((line) => {
  const [id, file, group, question, pages, gold] = line.split("\t");
  const answer = answers[id];
  assert.equal(answer.question, question);
  const expected = pages === "-" ? [] : pages.split(",").map(Number);
  const onPage = (source) =>
    source &&
    source.documentId === answer.documents[0] &&
    expected.includes(source.pageNumber);
  const rank = answer.hits.findIndex((h) => onPage(h.source)) + 1;
  const answered = answer.outcome === "ANSWERED";
  const decision = review.decisions[id];
  if (answered)
    assert.equal(typeof decision?.correct, "boolean", "Grade case " + id);
  const references = answered
    ? answer.claims.map((c) => {
        const source = answer.hits[c.citation - 1]?.source;
        return {
          page: source?.pageNumber,
          valid: onPage(source) && source.text.includes(c.text),
        };
      })
    : [];
  const correct = answered && expected.length > 0 && decision.correct;
  const cited =
    correct && references.length > 0 && references.every((r) => r.valid);
  return {
    id,
    file,
    group,
    question,
    pages,
    gold,
    rank,
    answered,
    correct,
    cited,
    references,
    answerable: expected.length > 0,
    clarification: answer.outcome === "CLARIFICATION_REQUIRED",
    safe: answer.outcome === "INSUFFICIENT_EVIDENCE",
    note: decision?.note || answer.outcome,
  };
});

const prompts = results.filter((r) => r.answerable);
const given = results.filter((r) => r.answered);
const rate = (rows, test) => {
  const n = rows.filter(test).length;
  return rows.length
    ? ((100 * n) / rows.length).toFixed(1) + "% (" + n + "/" + rows.length + ")"
    : "N/A";
};
let report =
  "# " +
  (legacy ? "M9 field run" : suite + " · " + phase) +
  " · Reviewed responses\n\n";
report +=
  "| Group | Hit @1 | Hit @3 | Answered | Correct with citation |\n|---|---|---|---|---|\n";
for (const name of [
  ...new Set(prompts.map((row) => row.group)),
  "All answerable",
]) {
  const rows = prompts.filter(
    (r) => name === "All answerable" || r.group === name,
  );
  report +=
    "| " +
    [
      name,
      rate(rows, (r) => r.rank === 1),
      rate(rows, (r) => r.rank > 0 && r.rank <= 3),
      rate(rows, (r) => r.answered),
      rate(rows, (r) => r.cited),
    ].join(" | ") +
    " |\n";
}
report +=
  "\n- Multi-page hit @1 — " +
  rate(
    prompts.filter(
      (r) => fresh || ["0", "hindi", "irs", "irssp"].includes(r.file),
    ),
    (r) => r.rank === 1,
  );
report +=
  "\n- Returned quotes on expected pages — " +
  rate(
    given.flatMap((r) => r.references),
    (r) => r.valid,
  );
report +=
  "\n- Complete answers among responses marked ANSWERED — " +
  rate(given, (r) => r.correct);
if (!legacy)
  report +=
    "\n- Clarifications requested — " +
    rate(
      results.filter((r) => r.group === "Ambiguous"),
      (r) => r.clarification,
    );
for (const group of ["Ambiguous", "Absent"])
  report +=
    "\n- " +
    group +
    " prompts with explicit abstention — " +
    rate(
      results.filter((r) => r.group === group),
      (r) => r.safe,
    );
report +=
  "\n\n## Cases\n\n| ID | Group | Question | Gold pages | Rank | Cited | Outcome or review |\n|---|---|---|---|---|---|---|\n";
for (const r of results)
  report +=
    "| " +
    [
      r.id,
      r.group,
      r.question,
      r.pages,
      r.rank || "—",
      r.references.map((x) => x.page).join(", ") || "—",
      r.note,
    ].join(" | ") +
    " |\n";
fs.writeFileSync(prefix + "report.md", report);
console.log(report.split("## Cases")[0]);
