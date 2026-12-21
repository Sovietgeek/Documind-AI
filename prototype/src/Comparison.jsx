import React from "react";
import { FileText } from "lucide-react";

// Highlight changed tokens in the table while passing the untouched quote to the PDF reader.
function Excerpt({ quote, row }) {
  if (row.kind !== "DIFFERENCE") return quote.text;
  const others = row.quotes
    .filter((item) => item !== quote)
    .map((item) => new Set(item.text.toLowerCase().split(/\s+/)));
  return quote.text
    .split(/(\s+)/)
    .map((word, i) =>
      word.trim() && others.some((words) => !words.has(word.toLowerCase())) ? (
        <mark key={i}>{word}</mark>
      ) : (
        word
      ),
    );
}

function EvidenceCell({ row, id, file, preview }) {
  const quote = row.quotes.find((item) => item.documentId === id);
  if (!quote) return <td>—</td>;
  return (
    <td>
      <Excerpt quote={quote} row={row} />
      {file && (
        <button
          className="cite"
          aria-label={file.name + " page " + quote.pageNumber}
          onClick={() => preview(file, quote.pageNumber, quote.text)}
        >
          <FileText /> Page {quote.pageNumber}
        </button>
      )}
    </td>
  );
}

const conflictReasons = {
  FIXED_AMOUNT: "The same rule gives two different fixed amounts.",
  PERMISSION: "One clause permits what the other prohibits.",
  OBLIGATION: "One clause requires what the other forbids.",
};

const labels = {
  REVIEW: "Needs review",
  DIFFERENCE: "Other differences",
  SIMILARITY: "Matching text",
  EQUIVALENT: "Same rule, different wording",
  POSSIBLE_PARAPHRASE: "Possible paraphrases",
};

// Conflicts use only the two cited PDFs. Ordinary comparison rows keep all selected columns.
function EvidenceTable({ ids, files, rows, preview }) {
  return (
    <div className="comparison-scroll" tabIndex={0}>
      <table style={{ minWidth: ids.length * 210 }}>
        <thead>
          <tr>
            {ids.map((id) => (
              <th key={id} scope="col">
                {files.get(id)?.name ?? "Unavailable PDF"}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, index) => (
            <tr key={index}>
              {ids.map((id) => (
                <EvidenceCell
                  key={id}
                  id={id}
                  row={row}
                  file={files.get(id)}
                  preview={preview}
                />
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default function Comparison({ answer, documents, preview }) {
  const { rows } = answer.comparison;
  const files = new Map(documents.map((doc) => [doc.id, doc]));
  if (!rows.length)
    return (
      <p className="warning">
        No matching passages found across PDFs. Try a shared term or leave the
        topic blank.
      </p>
    );

  // Older saved comparisons have no detector output. Never present them as checked.
  const checked = rows.every((row) => Array.isArray(row.conflicts));
  const conflicts = rows.flatMap((row) =>
    (row.conflicts ?? []).map((finding) => ({ finding, row })),
  );
  const remaining = rows.filter((row) => !row.conflicts?.length);
  return (
    <div className="comparison">
      {conflicts.length > 0 ? (
        <section className="conflicts">
          <h3>
            Contradictions <small>{conflicts.length}</small>
          </h3>
          <p>
            Check the effective dates and exceptions on both pages before
            applying either rule.
          </p>
          {conflicts.map(({ finding, row }, index) => {
            const ids = [finding.leftId, finding.rightId];
            const pair = {
              ...row,
              quotes: row.quotes.filter((q) => ids.includes(q.documentId)),
            };
            return (
              <div key={index} className="conflict">
                <strong>{conflictReasons[finding.reason]}</strong>
                <EvidenceTable
                  ids={ids}
                  files={files}
                  rows={[pair]}
                  preview={preview}
                />
              </div>
            );
          })}
        </section>
      ) : (
        <p>
          {checked
            ? "No direct contradiction detected in the matched excerpts."
            : "Run Compare again to check these PDFs for contradictions."}
        </p>
      )}
      {Object.entries(labels).map(([kind, title]) => {
        const matches = remaining.filter((row) => row.kind === kind);
        if (!matches.length) return null;
        return (
          <section key={kind}>
            <h3>
              {title} <small>{matches.length}</small>
            </h3>
            {kind === "REVIEW" && (
              <p>
                These clauses may conflict. Check whether they apply to the same
                situation.
              </p>
            )}
            <EvidenceTable
              ids={answer.documents}
              files={files}
              rows={matches}
              preview={preview}
            />
          </section>
        );
      })}
    </div>
  );
}
