import React, { useEffect, useRef, useState } from "react";
import {
  ChevronLeft,
  ChevronRight,
  X,
  Download,
  ZoomIn,
  ZoomOut,
} from "lucide-react";
import { pdfEngine, samplePdf } from "./documents";

// PDFBox and PDF.js can split a sentence at different spaces or line breaks.
// Match the whole quote before highlighting any runs, never an unrelated fragment.
function matchingItems(items, quote) {
  const compact = (value) => value.normalize("NFKC").replace(/\s/g, "");
  const needle = compact(quote);
  if (!needle) return [];
  let pageText = "";
  const runs = [];
  for (const item of items) {
    if (!item.str) continue;
    const start = pageText.length;
    pageText += compact(item.str);
    runs.push({ item, start, end: pageText.length });
  }
  const from = pageText.indexOf(needle);
  if (from < 0) return [];
  return runs
    .filter((run) => run.end > from && run.start < from + needle.length)
    .map((run) => run.item);
}

export default function Reader({ hit, close }) {
  const { doc, index, line } = hit;
  const [page, go] = useState(index);
  const [zoom, scale] = useState(100);
  const [error, fail] = useState(false);
  const area = useRef();
  const closeButton = useRef(null);
  useEffect(() => {
    const opener = document.activeElement;
    closeButton.current?.focus();
    return () => {
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);
  const bytes = async () =>
    doc.file ? new Uint8Array(await doc.file.arrayBuffer()) : samplePdf(doc);
  useEffect(() => {
    if (doc.text) return;
    let cancelled = false;
    async function draw() {
      const engine = await pdfEngine();
      const task = engine.getDocument({ data: await bytes() });
      try {
        const pdf = await task.promise;
        const sheet = await pdf.getPage(page + 1);
        const view = sheet.getViewport({ scale: 2 });
        const canvas = document.createElement("canvas");
        canvas.width = view.width;
        canvas.height = view.height;
        const context = canvas.getContext("2d");
        await sheet.render({ canvasContext: context, viewport: view }).promise;
        if (line && page === index) {
          const { items } = await sheet.getTextContent();
          for (const match of matchingItems(items, line)) {
            const [x, y] = view.convertToViewportPoint(
              match.transform[4],
              match.transform[5],
            );
            context.fillStyle = "rgba(255,212,30,.38)";
            context.fillRect(
              x - 3,
              y - match.height * 2,
              match.width * 2 + 6,
              match.height * 2.6,
            );
          }
        }
        if (!cancelled) area.current.replaceChildren(canvas);
      } finally {
        await task.destroy();
      }
    }
    draw().catch((error) => {
      console.error(error);
      if (!cancelled) fail(true);
    });
    return () => {
      cancelled = true;
    };
  }, [page, hit]);
  async function download() {
    const a = document.createElement("a");
    a.href = URL.createObjectURL(
      doc.file || new Blob([await bytes()], { type: "application/pdf" }),
    );
    a.download = doc.name;
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 2000);
  }
  return (
    <aside
      className="reader"
      aria-label="PDF preview"
      onKeyDown={(event) => {
        if (event.key === "Escape") close();
      }}
    >
      <div className="bar">
        <strong>
          {doc.name} {doc.version && "· v" + doc.version}
        </strong>
        <button title="Download" onClick={() => download().catch(() => fail(true))}>
          <Download />
        </button>
        <button ref={closeButton} title="Close preview" onClick={close}>
          <X />
        </button>
      </div>
      <div className="tools">
        <button
          disabled={!page}
          onClick={() => go(page - 1)}
          title="Previous page"
        >
          <ChevronLeft />
        </button>
        {page + 1} / {doc.pageCount ?? doc.pages.length}
        <button
          disabled={page === (doc.pageCount ?? doc.pages.length) - 1}
          onClick={() => go(page + 1)}
          title="Next page"
        >
          <ChevronRight />
        </button>
        <button
          title="Zoom out"
          disabled={zoom <= 75}
          onClick={() => scale(zoom - 25)}
        >
          <ZoomOut />
        </button>
        {zoom}%
        <button
          title="Zoom in"
          disabled={zoom >= 200}
          onClick={() => scale(zoom + 25)}
        >
          <ZoomIn />
        </button>
      </div>
      <div className="paperArea">
        {error ? (
          "Preview unavailable"
        ) : (
          <div className="paper" ref={area} style={{ width: zoom + "%" }}>
            {doc.text
              ? doc.pages[0].lines.map((s, i) => (
                  <p key={i}>{s === line ? <mark>{s}</mark> : s}</p>
                ))
              : "Opening page…"}
          </div>
        )}
      </div>
      {line && (
        <button className="quote" onClick={() => go(index)}>
          “{line}”
        </button>
      )}
    </aside>
  );
}
