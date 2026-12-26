import React, { useEffect, useRef, useState } from "react";
import {
  ArrowUp,
  Columns2,
  ChevronDown,
  ChevronRight,
  FileText,
  Files,
  Layers,
  History,
  LogOut,
  Menu,
  MessageSquare,
  Paperclip,
  PanelLeft,
  Plus,
  SquarePen,
  Upload,
} from "lucide-react";
import VersionHistory, { lineage } from "./VersionHistory";
import Notifications, { usePdfTasks } from "./Notifications";
import Comparison from "./Comparison";
import SourcePicker from "./SourcePicker";
import Reader from "./Reader";
import { ThemeButton } from "./ThemeButton";
import {
  library,
  versionsFor,
  reportFor,
  original,
  personalProject,
  askPdfs,
  threadsFor,
  threadFor,
  logout,
  SessionExpired,
} from "./api";
import "./workspace.css";

const MOBILE_NAV = "(max-width: 849px)";

function useMobileNavigation() {
  const [mobile, setMobile] = useState(() => matchMedia(MOBILE_NAV).matches);
  useEffect(() => {
    const query = matchMedia(MOBILE_NAV);
    const update = () => setMobile(query.matches);
    query.addEventListener("change", update);
    return () => query.removeEventListener("change", update);
  }, []);
  return mobile;
}

// Highlight tokens unique to this version without altering the text sent to the PDF reader.
function changedText(text, other) {
  if (!other) return text;
  const words = new Set(other.claims.flatMap((c) => c.text.split(/\s+/)));
  return text
    .split(/(\s+)/)
    .map((word, index) =>
      word.trim() && !words.has(word) ? <mark key={index}>{word}</mark> : word,
    );
}

// Keep clarification separate from quoted evidence. The next message stays in this thread.
function clarification(question) {
  if (/[\u0900-\u097f]/u.test(question)) {
    return "आप किस नियम, भुगतान या अवधि के बारे में पूछ रहे हैं? उसका नाम बताइए।";
  }
  if (/¿|cu[aá]nt|cu[aá]l/i.test(question)) {
    return "¿A qué pago, plazo o regla te refieres? Indica el concepto o la situación.";
  }
  if (/pay|cost|fee|penalty/i.test(question)) {
    return "Which payment, expense or violation do you mean?";
  }
  if (/submit|days|deadline/i.test(question)) {
    return "What are you submitting, and which deadline do you need?";
  }
  return "Which rule, amount or situation do you mean?";
}

function SourceAnswer({ answer, documents, preview, other }) {
  // Citation numbers refer to the original ranked hits, starting at one.
  // Never guess a page from the answer text or the filename.
  const supported = answer.outcome === "ANSWERED";
  const excerpts = answer.claims.length
    ? answer.claims
    : answer.hits
        .slice(0, 2)
        .map((hit, i) => ({ citation: i + 1, text: hit.source.text }));
  return (
    <div className="turn">
      <div className="question">{answer.question}</div>
      {answer.resolvedQuestion &&
        answer.resolvedQuestion !== answer.question && (
          <details className="warning">
            <summary>Question used for search</summary>
            {answer.resolvedQuestion}
          </details>
        )}
      <div className="author">
        <img src="/logo.svg" width="25" alt="" />
        DocuMind
      </div>
      {answer.comparison && (
        <Comparison answer={answer} documents={documents} preview={preview} />
      )}
      {answer.outcome === "CLARIFICATION_REQUIRED" ? (
        <div className="answer">{clarification(answer.question)}</div>
      ) : (
        !answer.comparison &&
        !supported && (
          <div className="warning">
            {answer.outcome === "SEARCH_ONLY"
              ? "The model is unavailable. Showing search results only."
              : "I couldn’t verify an answer. Here are the closest passages."}
          </div>
        )
      )}
      {excerpts.map((claim, i) => {
        const source = answer.hits[claim.citation - 1]?.source;
        const doc = documents.find((d) => d.id === source?.documentId);
        return (
          <div className="answer" key={i}>
            {claim.calculation && <div><strong>{claim.calculation}</strong></div>}
            {changedText(claim.text, other)}
            <div>
              {doc && source.pageNumber ? (
                <button
                  className="cite"
                  onClick={() => preview(doc, source.pageNumber, claim.text)}
                >
                  <FileText />
                  {doc.name} · p. {source.pageNumber}
                  <ChevronRight />
                </button>
              ) : (
                <small>{source?.location}</small>
              )}
            </div>
          </div>
        );
      })}
      {answer.partial && (
        <p>Only part of the selected evidence was available.</p>
      )}
    </div>
  );
}

export default function Workspace({ email, exit, theme }) {
  const [allFiles, setDocuments] = useState([]);
  const [versions, setVersions] = useState([]);
  const [current, setCurrent] = useState(null);
  const [report, setReport] = useState({ id: null, items: [] });
  const replacing = useRef(null);
  const [projectId, setProjectId] = useState(null);
  // Keep retired PDFs available to the reader, but out of new questions.
  const documents = allFiles.filter(
    (file) => !versions.some((v) => v.previousId === file.id),
  );
  const [selected, select] = useState([]);
  const [history, setHistory] = useState([]);
  const [compare, setCompare] = useState(false);
  const [turns, setTurns] = useState([]);
  const [question, type] = useState("");
  const [busy, setBusy] = useState("Opening your library…");
  const [error, setError] = useState("");
  const [view, setView] = useState("Home");
  const [modal, show] = useState(false);
  const [reader, open] = useState(null);
  const [side, toggle] = useState(false);
  const mobile = useMobileNavigation();
  const [filter, search] = useState("");
  const project = useRef(null);
  const fileInput = useRef(null);
  const bottom = useRef(null);
  const composer = useRef(null);

  const inbox = usePdfTasks(projectId, refreshProcessed, exit, setError);

  // Update the library in place. A background completion must never navigate away or clear a draft.
  async function refreshProcessed(completed, initial) {
    const [files, links] = await Promise.all([
      library(),
      versionsFor(projectId),
    ]);
    setDocuments(files);
    setVersions(links);
    const successor = (id) => {
      for (const link of [...links].reverse())
        if (link.previousId === id) id = link.currentId;
      return id;
    };
    const newest = completed.find(
      (task) => task.state === "DONE" && !task.previousId,
    );
    select((ids) => {
      if (
        !initial &&
        newest &&
        view === "Home" &&
        !question &&
        !modal &&
        !busy &&
        !compare
      )
        return [successor(newest.documentId)];
      return [...new Set(ids.map(successor))];
    });
    if (current && current !== successor(current)) {
      const next = successor(current);
      const items = await reportFor(projectId, next);
      setCurrent((id) => (id === current ? next : id));
      setReport((old) =>
        old.id && old.id !== current ? old : { id: next, items },
      );
    }
    const last = turns.at(-1);
    if (last && last.documents.some((id) => id !== successor(id))) {
      const saved = await threadFor(projectId, last.threadId);
      setTurns((existing) =>
        existing.at(-1)?.threadId === last.threadId ? saved : existing,
      );
    }
  }

  // A single request owns the progress message. Keep it visible during local inference.
  async function run(label, task) {
    setError("");
    setBusy(label);
    try {
      await task();
    } catch (e) {
      if (e instanceof SessionExpired) exit();
      else setError(e.message);
    } finally {
      setBusy("");
    }
  }
  function load() {
    run("Opening your library…", async () => {
      const docs = await library();
      setDocuments(docs);

      project.current = await personalProject();
      const links = await versionsFor(project.current.id);
      setVersions(links);
      select(
        docs
          .filter((doc) => !links.some((v) => v.previousId === doc.id))
          .slice(0, 6)
          .map((doc) => doc.id),
      );
      setHistory(await threadsFor(project.current.id));
      setProjectId(project.current.id);
    });
  }
  useEffect(load, []);
  useEffect(() => {
    if (turns.at(-1)?.comparison) {
      bottom.current?.previousElementSibling?.scrollIntoView({
        block: "start",
      });
    } else bottom.current?.scrollIntoView({ block: "end" });
  }, [turns]);

  const menuButton = useRef(null);
  const sidebar = useRef(null);
  const drawerOpen = mobile && side;
  function closeDrawer() {
    toggle(false);
    requestAnimationFrame(() => menuButton.current?.focus());
  }
  useEffect(() => {
    if (!drawerOpen) return;
    sidebar.current?.querySelector("button")?.focus();
    function dismiss(event) {
      if (event.key !== "Escape") return;
      closeDrawer();
    }
    document.addEventListener("keydown", dismiss);
    return () => document.removeEventListener("keydown", dismiss);
  }, [drawerOpen]);

  function navigate(next) {
    if (drawerOpen) closeDrawer();
    setView(next);
    show(false);
    open(null);
    search("");
    setCompare(false);
    type("");
    setError("");
    if (next === "Home") setTurns([]);
  }
  async function preview(doc, page = 1, line = "") {
    await run("Opening PDF…", async () => {
      const file = await original(doc.id);
      open({ doc: { ...doc, file }, index: page - 1, line });
    });
  }
  function chooseFile(previous = null) {
    replacing.current = previous;
    fileInput.current.click();
  }
  function showVersions(id) {
    setCurrent(id);
    navigate("Versions");
    loadReport(id);
  }
  function loadReport(id) {
    setReport({ id: null, items: [] });
    if (versions.some((v) => v.currentId === id)) {
      run("Opening changes…", async () => {
        setReport({ id, items: await reportFor(project.current.id, id) });
      });
    }
  }
  function upload(event) {
    const file = event.target.files[0];
    event.target.value = "";
    if (file) inbox.upload(file, replacing.current);
  }
  function openTask(task) {
    if (task.previousId) {
      const latest = documents.find((doc) =>
        lineage(doc.id, versions).includes(task.documentId),
      );
      setCurrent(latest?.id ?? task.documentId);
      navigate("Versions");
      loadReport(task.documentId);
    } else {
      const file = allFiles.find((doc) => doc.id === task.documentId);
      if (file) preview(file);
    }
  }
  const failedVersion = inbox.tasks.find(
    (task) =>
      task.previousId === current && task.state === "FAILED" && task.documentId,
  );
  // A conversation has a fixed set of sources. Reordering PDFs keeps the same context.
  const last = turns.at(-1);
  const changed =
    last &&
    (selected.length !== last.documents.length ||
      selected.some((id) => !last.documents.includes(id)));
  async function resume(item) {
    await run("Opening chat…", async () => {
      const saved = await threadFor(project.current.id, item.threadId);
      navigate("Chat");
      setTurns(saved);
      select(saved.at(-1).documents);
    });
  }
  function ask() {
    if (busy || (!compare && !question.trim())) return;
    if (!documents.length) return chooseFile();
    if (selected.length < (compare ? 2 : 1)) return show(true);
    const text = question.trim() || "Compare selected PDFs";
    run(compare ? "Comparing PDFs…" : "Searching your documents…", async () => {
      const previous = changed ? null : last;
      const result = await askPdfs(
        project.current.id,
        text,
        selected,
        previous,
        compare,
      );
      const summary = {
        threadId: result.threadId,
        title: previous
          ? (history.find((item) => item.threadId === result.threadId)?.title ??
            turns[0].question)
          : text,
        turns: result.turnNumber,
      };
      setHistory((items) =>
        [
          summary,
          ...items.filter((item) => item.threadId !== result.threadId),
        ].slice(0, 20),
      );
      setTurns(previous ? [...turns, result] : [result]);
      navigate("Chat");
    });
  }
  const toolbar = (
    <div className="composer">
      {changed && (
        <small>Different PDFs selected. Sending starts a new chat.</small>
      )}
      <textarea
        aria-label={compare ? "Comparison topic" : "Question about your PDFs"}
        ref={composer}
        maxLength="600"
        rows="2"
        value={question}
        onChange={(e) => type(e.target.value)}
        placeholder={
          compare
            ? "Comparison topic (optional)"
            : last && !changed
              ? "Ask a follow-up…"
              : documents.length
                ? "Ask anything about your documents…"
                : "Upload a PDF to ask your first question"
        }
        disabled={!!busy}
        onKeyDown={(e) => {
          if (e.key === "Enter" && !e.shiftKey && !e.nativeEvent.isComposing) {
            e.preventDefault();
            ask();
          }
        }}
      />
      <div className="row">
        <button
          title="Upload PDF"
          disabled={!!busy}
          onClick={() => chooseFile()}
        >
          <Paperclip />
        </button>
        <button className="scope" disabled={!!busy} onClick={() => show(true)}>
          <Layers />
          {selected.length} selected
          <ChevronDown />
        </button>
        <button
          className="compare-toggle"
          title="Compare PDFs"
          aria-label="Compare PDFs"
          aria-pressed={compare}
          disabled={!!busy}
          onClick={() => {
            setCompare(!compare);
            if (!compare && selected.length < 2) show(true);
            else composer.current?.focus();
          }}
        >
          <Columns2 />
          <span>Compare</span>
        </button>
        <button
          title={compare ? "Run comparison" : "Send question"}
          className="send"
          disabled={
            !!busy || (!compare && !question.trim()) || !project.current
          }
          onClick={ask}
        >
          <ArrowUp />
        </button>
      </div>
    </div>
  );
  const docList = (items) => (
    <div className="files">
      {items.map((doc) => (
        <div className="file" key={doc.id}>
          <button
            className="filename"
            disabled={!!busy}
            onClick={() => preview(doc)}
          >
            <span className="fileIcon">
              <FileText />
              <small>PDF</small>
            </span>
            <span>
              {doc.name}
              <small>
                {doc.pageCount} {doc.pageCount === 1 ? "page" : "pages"} ·{" "}
                {doc.status === "INDEXED" ? "Ready" : doc.status.toLowerCase()}
              </small>
            </span>
          </button>
          <span className="date">{doc.date}</span>
          <button
            title="Version history"
            disabled={!!busy || doc.status !== "INDEXED"}
            onClick={() => showVersions(doc.id)}
          >
            <History /> v{lineage(doc.id, versions).length}
          </button>
          <button
            title="Ask about this PDF"
            disabled={!!busy}
            onClick={() => {
              navigate("Home");
              select([doc.id]);
              setTimeout(() => composer.current?.focus(), 0);
            }}
          >
            <MessageSquare />
          </button>
        </div>
      ))}
      {!items.length && <p className="empty">No matching PDFs.</p>}
    </div>
  );
  const name = email.split("@")[0];
  return (
    <div
      className={
        "app connected " + (theme.dark ? "dark " : "") + (side ? "toggle" : "")
      }
    >
      <input
        ref={fileInput}
        type="file"
        accept="application/pdf,.pdf"
        hidden
        onChange={upload}
      />
      {drawerOpen && <div className="scrim" onClick={closeDrawer} />}
      <aside className="sidebar" id="workspace-sidebar" ref={sidebar}>
        <div className="brand">
          <img src="/logo.svg" alt="" />
          DocuMind
          <button title="Toggle sidebar" onClick={drawerOpen ? closeDrawer : () => toggle(true)}>
            <PanelLeft />
          </button>
        </div>
        <button
          className="new"
          disabled={!!busy}
          onClick={() => {
            navigate("Home");
            setTimeout(() => composer.current?.focus(), 0);
          }}
        >
          <SquarePen />
          New chat
          <Plus />
        </button>
        <nav aria-label="Workspace">
          {[
            ["Home", MessageSquare],
            ["Library", Files],
          ].map(([label, Icon]) => (
            <button
              key={label}
              disabled={!!busy}
              className={view === label ? "active" : ""}
              aria-current={view === label ? "page" : undefined}
              onClick={() => navigate(label)}
            >
              <Icon />
              {label}
            </button>
          ))}
        </nav>
        <div className="label">Recent chats</div>
        <div className="history">
          {history.map((item) => (
            <button
              key={item.threadId}
              disabled={!!busy}
              onClick={() => resume(item)}
            >
              <MessageSquare />
              <span>{item.title}</span>
            </button>
          ))}
        </div>
        <button
          className="profile"
          disabled={!!busy}
          title="Sign out"
          aria-label="Sign out"
          onClick={() =>
            run("Signing out…", async () => {
              await logout();
              exit();
            })
          }
        >
          <i>{name.slice(0, 2).toUpperCase()}</i>
          <span>{name}</span>
          <LogOut />
        </button>
      </aside>
      <div className="workspace" inert={drawerOpen}>
        <header>
          <button
            className="hamburger"
            title="Menu"
            ref={menuButton}
            aria-controls="workspace-sidebar"
            aria-expanded={mobile ? side : !side}
            onClick={() => toggle(!side)}
          >
            <Menu />
          </button>
          <span className="workspace-title">{view === "Home" ? "Workspace" : view}</span>
          <div className="search">
            <Notifications inbox={inbox} disabled={!!busy} onOpen={openTask} />
            <ThemeButton {...theme} />
          </div>
          <button
            className="upload"
            disabled={!!busy}
            onClick={() => chooseFile()}
          >
            <Upload />
            Upload
          </button>
        </header>
        {busy && (
          <div role="status" className="progress">
            {busy}
          </div>
        )}
        {error && (
          <div role="alert">
            {error}
            <button onClick={() => (!project.current ? load() : setError(""))}>
              {project.current ? "Dismiss" : "Retry"}
            </button>
          </div>
        )}
        <main className={view === "Chat" ? "thread" : ""}>
          {view === "Versions" ? (
            <VersionHistory
              current={current}
              versions={versions}
              documents={allFiles}
              report={report}
              busy={!!busy}
              preview={preview}
              upload={() => chooseFile(current)}
              loadReport={loadReport}
              back={() => navigate("Library")}
              retry={failedVersion ? () => inbox.retry(failedVersion) : null}
              renderAnswer={(answer, other) => (
                <SourceAnswer
                  answer={answer}
                  other={other}
                  documents={allFiles}
                  preview={preview}
                />
              )}
            />
          ) : view === "Chat" ? (
            <>
              <div className="conversation">
                {turns.map((item, i) => (
                  <SourceAnswer
                    key={i}
                    answer={item}
                    documents={documents}
                    preview={preview}
                  />
                ))}
                <div ref={bottom} />
              </div>
              <div className="dock">{toolbar}</div>
            </>
          ) : (
            <div className="home">
              {view === "Home" ? (
                <>
                  <div className="workspace-intro">
                    <h1>Ask your PDFs</h1>
                    {toolbar}
                  </div>
                  <div className="sectionTitle">
                    <h2>Recent documents</h2>
                    <button onClick={() => navigate("Library")}>
                      View all <ChevronRight />
                    </button>
                  </div>
                </>
              ) : (
                <>
                  <h1>Library</h1>
                  <input
                    className="filter"
                    placeholder="Search documents"
                    aria-label="Search documents"
                    type="search"
                    value={filter}
                    onChange={(e) => search(e.target.value)}
                  />
                </>
              )}
              {documents.length
                ? docList(
                    view === "Home"
                      ? documents.slice(0, 4)
                      : documents.filter((d) =>
                          d.name.toLowerCase().includes(filter.toLowerCase()),
                        ),
                  )
                : !busy && (
                    <button className="addFirst" onClick={() => chooseFile()}>
                      <Upload />
                      Upload your first PDF
                    </button>
                  )}
            </div>
          )}
        </main>
      </div>
      {reader && (
        <Reader
          key={reader.doc.id + ":" + reader.index}
          hit={reader}
          close={() => open(null)}
        />
      )}
      {modal && (
        <SourcePicker
          documents={documents}
          selected={selected}
          compare={compare}
          select={select}
          close={() => show(false)}
        />
      )}
    </div>
  );
}
