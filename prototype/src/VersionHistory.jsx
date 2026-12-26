import React from "react";
import { ArrowLeft, FileText, Upload } from "lucide-react";

const verdicts = {
  CHANGED: "Previous evidence changed",
  UNCHANGED: "Same answer",
  NEW_EVIDENCE: "New evidence",
  REVIEW: "Needs review",
};

// Traverse immutable file links backwards. Never infer a version from filenames or upload dates.
export function lineage(id, versions) {
  const chain = [id];
  let link;
  while ((link = versions.find((v) => v.currentId === chain.at(-1)))) {
    if (chain.includes(link.previousId)) break;
    chain.push(link.previousId);
  }
  return chain.reverse();
}

export default function VersionHistory({
  current,
  versions,
  documents,
  report,
  busy,
  preview,
  upload,
  loadReport,
  back,
  retry,
  renderAnswer,
}) {
  const chain = lineage(current, versions);
  const files = chain.map((id) => documents.find((doc) => doc.id === id));
  const selected = chain.indexOf(report.id);
  return (
    <div className="page versions">
      <button disabled={busy} onClick={back}>
        <ArrowLeft /> Library
      </button>
      <div className="sectionTitle">
        <h2>Version history</h2>
        <button className="primary" disabled={busy} onClick={upload}>
          <Upload /> Upload new version
        </button>
      </div>
      {files
        .map(
          (file, index) =>
            file && (
              <div className="version-file" key={file.id}>
                <button disabled={busy} onClick={() => preview(file)}>
                  <FileText />v{index + 1} · {file.name}
                </button>
                <small>{file.date}</small>
                {index > 0 && (
                  <button
                    disabled={busy}
                    aria-pressed={report.id === file.id}
                    onClick={() => loadReport(file.id)}
                  >
                    View changes
                  </button>
                )}
              </div>
            ),
        )
        .reverse()}
      {retry && !busy && (
        <button className="primary" onClick={retry}>
          Retry recheck
        </button>
      )}
      {selected < 1 ? (
        <p>
          Upload the revised PDF to recheck saved answers and comparisons. You
          can still open the original.
        </p>
      ) : (
        <section className="report">
          <h2>
            v{selected} → v{selected + 1}
          </h2>
          <p>
            {report.items.length
              ? report.items.length +
                " rechecked · " +
                report.items.filter((item) => item.verdict === "CHANGED")
                  .length +
                " changed"
              : "No saved questions used the previous version."}
          </p>
          {report.items.map(({ before, after, verdict }, index) => (
            <article key={index}>
              <small className="verdict" data-status={verdict}>
                {verdicts[verdict]}
              </small>
              <h3>{before.question}</h3>
              {verdict === "REVIEW" && (
                <p>
                  The new PDF did not produce a verified result. Check the pages
                  before using the previous answer.
                </p>
              )}
              <div className={before.comparison ? "" : "revision-pair"}>
                <div>
                  <strong>Before · v{selected}</strong>
                  {renderAnswer(before, verdict === "CHANGED" ? after : null)}
                </div>
                <div>
                  <strong>After · v{selected + 1}</strong>
                  {renderAnswer(after, verdict === "CHANGED" ? before : null)}
                </div>
              </div>
            </article>
          ))}
        </section>
      )}
    </div>
  );
}
