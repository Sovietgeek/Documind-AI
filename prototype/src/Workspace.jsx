import React, { useEffect, useRef, useState } from "react";
import {
  ArrowUp,
  ChevronDown,
  ChevronRight,
  FileText,
  Files,
  Folder,
  Layers,
  LogOut,
  Menu,
  MessageSquare,
  Paperclip,
  PanelLeft,
  Plus,
  SquarePen,
  Upload,
  X,
} from "lucide-react";
import Landscape from "./Landscape";
import Reader from "./Reader";
import { ThemeButton } from "./ThemeButton";
import {
  library,
  uploadPdf,
  original,
  personalProject,
  askPdfs,
  historyFor,
  logout,
  SessionExpired,
} from "./api";
import "./workspace.css";

function SourceAnswer({ answer, documents, preview }) {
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
      <div className="author">
        <img src="/logo.svg" width="25" alt="" />
        DocuMind
      </div>
      {!supported && (
        <div className="warning">
          {answer.outcome === "SEARCH_ONLY"
            ? "The model is unavailable. Showing search results only."
            : "I couldn’t verify an answer. Here are the closest passages."}
        </div>
      )}
      {excerpts.map((claim, i) => {
        const source = answer.hits[claim.citation - 1]?.source;
        const doc = documents.find((d) => d.id === source?.documentId);
        return (
          <div className="answer" key={i}>
            {claim.text}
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
  const [documents, setDocuments] = useState([]);
  const [selected, select] = useState([]);
  const [history, setHistory] = useState([]);
  const [turns, setTurns] = useState([]);
  const [question, type] = useState("");
  const [busy, setBusy] = useState("Opening your library…");
  const [error, setError] = useState("");
  const [view, setView] = useState("Home");
  const [modal, show] = useState(false);
  const [reader, open] = useState(null);
  const [side, toggle] = useState(false);
  const [filter, search] = useState("");
  const project = useRef(null);
  const fileInput = useRef(null);
  const bottom = useRef(null);
  const composer = useRef(null);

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
      select(docs.slice(0, 6).map((d) => d.id));
      project.current = await personalProject();
      const previous = await historyFor(project.current.id);
      setHistory(previous.filter((a) => !a.revision && a.documents.length));
    });
  }
  useEffect(load, []);
  useEffect(() => {
    bottom.current?.scrollIntoView({ block: "end" });
  }, [turns, busy]);

  function navigate(next) {
    if (innerWidth < 850) toggle(false);
    setView(next);
    show(false);
    open(null);
    search("");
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
  function upload(event) {
    const file = event.target.files[0];
    event.target.value = "";
    if (!file) return;
    run("Reading and indexing " + file.name + "…", async () => {
      const doc = await uploadPdf(file);
      setDocuments((current) => [doc, ...current]);
      select([doc.id]);
      navigate("Home");
      if (doc.status === "FAILED")
        setError("Saved. Indexing failed for this PDF.");
    });
  }
  function ask() {
    if (busy || !question.trim()) return;
    if (!documents.length) return fileInput.current.click();
    if (!selected.length) return show(true);
    const text = question.trim();
    run("Searching your documents…", async () => {
      // Only selected IDs go to the server. The server checks ownership again.
      const result = await askPdfs(project.current.id, text, selected);
      setHistory((items) => [result, ...items].slice(0, 10));
      setTurns((items) => [...items, result]);
      navigate("Chat");
    });
  }
  const toolbar = (
    <div className="composer">
      <textarea
        ref={composer}
        maxLength="600"
        rows="2"
        value={question}
        onChange={(e) => type(e.target.value)}
        placeholder={
          documents.length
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
          onClick={() => fileInput.current.click()}
        >
          <Paperclip />
        </button>
        <button className="scope" disabled={!!busy} onClick={() => show(true)}>
          <Layers />
          {selected.length} selected
          <ChevronDown />
        </button>
        <button
          title="Send question"
          className="send"
          disabled={!!busy || !question.trim() || !project.current}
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
      {side && <div className="scrim" onClick={() => toggle(false)} />}
      <aside className="sidebar">
        <div className="brand">
          <img src="/logo.svg" alt="" />
          DocuMind
          <button title="Toggle sidebar" onClick={() => toggle(!side)}>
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
        <nav>
          {[
            ["Home", MessageSquare],
            ["Library", Files],
          ].map(([label, Icon]) => (
            <button
              key={label}
              disabled={!!busy}
              className={view === label ? "active" : ""}
              onClick={() => navigate(label)}
            >
              <Icon />
              {label}
            </button>
          ))}
        </nav>
        <div className="label">Recent questions</div>
        <div className="history">
          {history.map((item, i) => (
            <button
              key={i}
              disabled={!!busy}
              onClick={() => {
                navigate("Chat");
                setTurns([item]);
                select(item.documents);
              }}
            >
              <MessageSquare />
              <span>{item.question}</span>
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
      <div className="workspace">
        <header>
          <button
            className="hamburger"
            title="Menu"
            onClick={() => toggle(!side)}
          >
            <Menu />
          </button>
          <Folder /> Personal <span className="crumb">/ {view}</span>
          <div className="search">
            <ThemeButton {...theme} />
          </div>
          <button
            className="upload"
            disabled={!!busy}
            onClick={() => fileInput.current.click()}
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
          {view === "Chat" ? (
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
                  <div className="hero">
                    <Landscape />
                    <div className="fade" />
                    <div className="welcome">
                      <h1>Welcome back, {name}</h1>
                      <p>What would you like to know?</p>
                    </div>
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
                    <button
                      className="addFirst"
                      onClick={() => fileInput.current.click()}
                    >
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
        <div className="backdrop">
          <div className="modal" role="dialog">
            <div className="bar">
              <h2>Sources</h2>
              <button title="Close" onClick={() => show(false)}>
                <X />
              </button>
            </div>
            <p>Choose up to six PDFs for this question.</p>
            {documents.map((d) => (
              <label key={d.id}>
                <input
                  type="checkbox"
                  checked={selected.includes(d.id)}
                  disabled={selected.length >= 6 && !selected.includes(d.id)}
                  onChange={(e) =>
                    select(
                      e.target.checked
                        ? [...selected, d.id]
                        : selected.filter((id) => id !== d.id),
                    )
                  }
                />
                {d.name}
              </label>
            ))}
            <button className="primary" onClick={() => show(false)}>
              Done
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
