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

// Keep column order stable even when a match involves only a subset of the PDFs.
export default function Comparison({ answer, documents, preview }) {
  const { rows } = answer.comparison;
  const files = answer.documents.map((id) =>
    documents.find((doc) => doc.id === id),
  );
  if (!rows.length)
    return (
      <p className="warning">
        No matching passages found across PDFs. Try a shared term or leave the
        topic blank.
      </p>
    );

  return (
    <div className="comparison">
      <p>
        Comparing excerpts from {files.length} PDFs. A dash means no matching
        excerpt was found.
      </p>
      {["DIFFERENCE", "SIMILARITY", "POSSIBLE_PARAPHRASE"].map((kind) => {
        const matches = rows.filter((row) => row.kind === kind);
        if (kind === "POSSIBLE_PARAPHRASE" && !matches.length) return null;
        const titles = {
          DIFFERENCE: "Differences in wording",
          SIMILARITY: "Similarities · matching text",
          POSSIBLE_PARAPHRASE: "Possible similarities · review wording",
        };
        return (
          <section key={kind}>
            <h3>
              {titles[kind]} <small>{matches.length}</small>
            </h3>
            {matches.length === 0 ? (
              <p>No matches in these excerpts.</p>
            ) : (
              <div className="comparison-scroll" tabIndex={0}>
                <table style={{ minWidth: files.length * 210 }}>
                  <thead>
                    <tr>
                      {files.map((file, i) => (
                        <th key={answer.documents[i]} scope="col">
                          {file?.name ?? "Unavailable PDF"}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {matches.map((row, index) => (
                      <tr key={index}>
                        {answer.documents.map((id, i) => (
                          <EvidenceCell
                            key={id}
                            id={id}
                            row={row}
                            file={files[i]}
                            preview={preview}
                          />
                        ))}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        );
      })}
    </div>
  );
}
