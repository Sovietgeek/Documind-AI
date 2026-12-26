function policy(id, name, date, leave, notice = 30) {
  const entries = [
    [
      "Annual leave",
      "Full-time employees receive " + leave + " days of paid leave per year.",
      "Leave is calculated per calendar year.",
    ],
    [
      "Carryover",
      "Up to 5 unused days can be carried into the next year.",
      "Use these days by March 31.",
    ],
    [
      "Sick leave",
      "Employees may take 10 paid sick days each year.",
      "Notify your manager as early as possible.",
    ],
    [
      "Notice period",
      "The notice period is " + notice + " calendar days.",
      "Submit written notice to your team lead.",
    ],
    [
      "Remote work",
      "Employees may work remotely 2 days per week.",
      "Agree on your schedule with your manager.",
    ],
  ];
  return {
    id,
    name: name + ".pdf",
    date,
    version: 1,
    pages: entries.map(([title, ...lines]) => ({ title, lines })),
  };
}
export const samples = [
  policy("leave", "Leave Policy", "Today", 21),
  policy("book", "Employee Handbook", "Yesterday", 18),
  policy("contract", "Employment Agreement", "Dec 12", 21, 60),
];
export const nextPolicy = policy("leave", "Leave Policy", "Just now", 24);
export async function pdfEngine() {
  const engine = await window.loadPdfEngine();
  engine.GlobalWorkerOptions.workerSrc = "/pdf.worker.min.mjs";
  return engine;
}
export async function samplePdf(doc) {
  const { PDFDocument, StandardFonts, rgb } = await import("pdf-lib");
  const pdf = await PDFDocument.create();
  const bold = await pdf.embedFont(StandardFonts.HelveticaBold);
  const regular = await pdf.embedFont(StandardFonts.Helvetica);
  doc.pages.forEach(({ title, lines }, i) => {
    const page = pdf.addPage([480, 620]);
    const write = (text, y, size, font = regular) =>
      page.drawText(text, {
        x: 40,
        y,
        size,
        font,
        color: rgb(0.14, 0.16, 0.26),
      });
    write("NORTHSTAR     /     PEOPLE OPERATIONS", 560, 10, bold);
    write(doc.name.replace(".pdf", "") + "    /    v" + doc.version, 512, 13);
    write(title, 435, 26, bold);
    write(lines[0], 390, 13);
    write("Guidance", 328, 15, bold);
    write(lines[1], 297, 12);
    write(
      "For questions about this policy, contact People Operations.",
      270,
      12,
    );
    write("Internal reference     /     Sample document", 48, 10);
    page.drawText(String(i + 1), { x: 425, y: 48, size: 10 });
  });
  return pdf.save();
}

export async function readFile(file) {
  if (file.size > 10485760) throw Error("Choose a file under 10 MB.");
  const doc = {
    id: crypto.randomUUID(),
    name: file.name,
    version: 1,
    date: "Just now",
    file,
    pages: [],
  };
  if (/\.pdf$/i.test(file.name)) {
    const pdf = await (
      await pdfEngine()
    ).getDocument({ data: await file.arrayBuffer() }).promise;
    if (pdf.numPages > 100) throw Error("Choose a PDF with up to 100 pages.");
    for (let i = 1; i <= pdf.numPages; i++) {
      const page = await pdf.getPage(i);
      const { items } = await page.getTextContent();
      doc.pages.push({
        title: "Page " + i,
        lines: items.map((item) => item.str?.trim()).filter(Boolean),
      });
    }
    await pdf.loadingTask?.destroy();
  } else if (/\.(txt|md)$/i.test(file.name)) {
    doc.text = true;
    doc.pages.push({
      title: file.name,
      lines: (await file.text()).split(/\n|(?<=[.!?])\s+/).filter(Boolean),
    });
  } else throw Error("Choose a PDF, TXT or Markdown file.");
  return doc;
}

export function lookup(question, docs) {
  const q = question.toLowerCase();
  const topic = /carry|unused/.test(q)
    ? 1
    : /sick/.test(q)
      ? 2
      : /notice/.test(q)
        ? 3
        : /remote|home/.test(q)
          ? 4
          : /leave|vacation|holiday|days off/.test(q)
            ? 0
            : -1;
  const summary = /summar|overview/.test(q);
  const keys = (q.match(/[\p{L}\d]+/gu) || []).filter(
    (w) =>
      !"what how many are the this have do i get my a me for can is to of and in about does"
        .split(" ")
        .includes(w),
  );
  return docs.flatMap((doc) => {
    if (!doc.file && (topic >= 0 || summary)) {
      return (summary ? [0, 1, 2, 3, 4] : [topic]).map((index) => ({
        doc,
        index,
        line: doc.pages[index].lines[0],
        title: doc.pages[index].title,
      }));
    }
    const hits = doc.pages.flatMap(({ lines, title }, index) =>
      lines.map((line) => ({
        doc,
        index,
        line,
        title,
        score: keys.filter((word) => line.toLowerCase().includes(word)).length,
      })),
    );
    return summary
      ? hits.slice(0, 3)
      : hits
          .filter((hit) => hit.score)
          .sort((a, b) => b.score - a.score)
          .slice(0, 1);
  });
}

export function differences(left, right) {
  const rows = new Map();
  for (const doc of [left, right])
    doc.pages.forEach(({ lines, title }, index) => {
      for (const line of doc.file ? lines : lines.slice(0, 1)) {
        const key = doc.file
          ? line.toLowerCase().replace(/\d+/g, "#").replace(/\s+/g, " ")
          : title;
        const row = rows.get(key) || { title: doc.file ? "Text" : title };
        row[doc.id] = { doc, index, line };
        rows.set(key, row);
      }
    });
  return [...rows.values()].filter(
    (row) => row[left.id]?.line !== row[right.id]?.line,
  );
}
