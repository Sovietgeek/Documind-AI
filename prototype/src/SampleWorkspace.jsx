import React, { useRef, useState, useEffect } from "react";

import {
  ArrowUp,
  ArrowRight,
  ArrowLeftRight,
  BookOpen,
  ChevronDown,
  ChevronRight,
  Plus,
  Files,
  MessageSquare,
  History,
  Settings2,
  Search,
  Upload,
  Paperclip,
  Folder,
  Check,
  FileText,
  PanelLeft,
  X,
  TriangleAlert,
  RefreshCw,
  Bookmark,
  Copy,
  Sun,
  Moon,
  Layers,
  FileUp,
  Trash2,
  Menu,
  SquarePen,
  Ellipsis,
  CheckCheck,
} from "lucide-react";
import {
  samples,
  lookup,
  readFile,
  nextPolicy,
  differences,
} from "./documents";
import Reader from "./Reader";

import Landscape from "./Landscape";

const annual = "How many days of paid leave do I get?";
const prompts = [
  annual,
  "Can I carry over unused days?",
  "What is the notice period?",
];

function answer(question, docs) {
  return { question, ids: docs.map((d) => d.id), hits: lookup(question, docs) };
}
function workspace(name, docs = []) {
  return {
    name,
    docs,
    selected: docs.map((d) => d.id),
    chats: [],
    updates: [],
  };
}
const initial = workspace("Personal", samples);
initial.chats = [
  {
    id: "annual",
    title: "Annual leave entitlement",
    turns: [answer("What is my annual leave allowance?", samples.slice(0, 2))],
  },
  {
    id: "remote",
    title: "Remote work guidelines",
    turns: [answer("How often can I work remotely?", samples.slice(1))],
  },
  {
    id: "notice",
    title: "Notice period comparison",
    turns: [answer(prompts[2], samples)],
  },
];
function FileIcon({ doc }) {
  return (
    <span className={"fileIcon " + (doc.text ? "text" : "")}>
      <FileText />
      <small>{doc.text ? "TXT" : "PDF"}</small>
    </span>
  );
}
function Citation({ hit, open }) {
  return (
    <button className="cite" onClick={() => open(hit)}>
      <FileText />
      {hit.doc.name} · v{hit.doc.version}
      {!hit.doc.text && " · p. " + (hit.index + 1)}
      <ChevronRight />
    </button>
  );
}
function Answer({ turn, open, compare, save, notify }) {
  const { hits, previous } = turn;
  const conflict = hits.some((a) =>
    hits.some(
      (b) =>
        a.doc.id !== b.doc.id &&
        a.title === b.title &&
        a.line !== b.line &&
        !a.doc.file &&
        !b.doc.file,
    ),
  );
  return (
    <div className="turn">
      <div className="question">{turn.question}</div>
      <div className="author">
        <img src="/logo.svg" width="25" />
        DocuMind
      </div>
      {previous && (
        <details>
          <summary>Previous answer outdated · View original</summary>
          {previous.map((h, i) => (
            <p key={i}>
              {h.line} <Citation hit={h} open={open} />
            </p>
          ))}
        </details>
      )}
      {conflict && (
        <div className="warning">
          <TriangleAlert />
          The documents disagree. Check which terms apply to you.
        </div>
      )}
      {!hits.length && (
        <p>
          I couldn’t find matching text. Try a phrase from the document or
          change the sources.
        </p>
      )}
      {Object.entries(Object.groupBy(hits, (h) => h.line)).map(
        ([line, refs]) => (
          <div className="answer" key={line}>
            {line}
            <div>
              {refs.map((h, i) => (
                <Citation key={i} hit={h} open={open} />
              ))}
            </div>
          </div>
        ),
      )}
      {!!hits.length && (
        <div className="row actions">
          {conflict && (
            <button
              onClick={() =>
                compare(
                  hits[0].doc.id,
                  hits.find((h) => h.doc.id !== hits[0].doc.id).doc.id,
                )
              }
            >
              <ArrowLeftRight />
              Compare sources
            </button>
          )}
          <button
            title="Copy answer"
            onClick={async () => {
              await navigator.clipboard.writeText(
                hits.map((h) => h.line + " — " + h.doc.name).join("\n"),
              );
              notify("Answer copied");
            }}
          >
            <Copy />
          </button>
          <button onClick={save} title="Save answer">
            <Bookmark fill={turn.saved ? "currentColor" : "none"} />
            {turn.saved ? "Saved" : ""}
          </button>
        </div>
      )}
    </div>
  );
}
export default function SampleWorkspace() {
  const [spaces, setSpaces] = useState([initial]);
  const [space, setSpace] = useState(0);
  const w = spaces[space];
  const { docs, chats, updates, selected } = w;
  const change = (patch) =>
    setSpaces((list) =>
      list.map((item, i) => (i === space ? { ...item, ...patch } : item)),
    );
  const [view, setView] = useState("Home");
  const [chatId, setChat] = useState(null);
  const chat = chats.find((c) => c.id === chatId);
  const [modal, show] = useState("");
  const [target, setTarget] = useState(null);
  const [preview, open] = useState(null);
  const [query, type] = useState("");
  const [search, filter] = useState("");
  const [pair, setPair] = useState(["leave", "book"]);
  const [side, toggle] = useState(false);
  const [dark, theme] = useState(false);
  const [toast, say] = useState("");
  const [busy, wait] = useState("");
  const input = useRef();
  const end = useRef();
  const timer = useRef();
  function notify(message) {
    say(message);
    clearTimeout(timer.current);
    timer.current = setTimeout(() => say(""), 3000);
  }
  const sources = docs.filter((d) => selected.includes(d.id));
  const unread = updates.filter((u) => !u.read).length;
  function navigate(page, id = null) {
    setView(page);
    setChat(id);
    show("");
    open(null);
    filter("");
    type("");
    if (innerWidth < 850) toggle(false);
    document.querySelector("main")?.scrollTo(0, 0);
  }
  function compare(a, b) {
    setPair([a || docs[0]?.id, b || docs[1]?.id]);
    navigate("Compare");
  }
  function ask(q, scope = sources) {
    if (!q.trim()) return;
    if (!scope.length) return show(docs.length ? "Sources" : "Upload");
    const turn = answer(q.trim(), scope);
    const updated = chat
      ? { ...chat, turns: [...chat.turns, turn] }
      : { id: crypto.randomUUID(), title: q.trim(), turns: [turn] };
    change({ chats: [updated, ...chats.filter((c) => c !== chat)] });
    navigate("Chat", updated.id);
  }
  function openChat(c) {
    change({
      selected: c.turns
        .at(-1)
        .ids.filter((id) => docs.some((d) => d.id === id)),
    });
    navigate("Chat", c.id);
  }
  useEffect(() => {
    end.current?.scrollIntoView({ block: "end" });
  }, [chatId, chat?.turns.length]);
  useEffect(() => {
    function key(e) {
      if (e.key === "Escape") {
        show("");
        open(null);
      }
      if ((e.ctrlKey || e.metaKey) && e.key === "k") {
        e.preventDefault();
        filter("");
        show("Search");
      }
    }
    window.addEventListener("keydown", key);
    return () => window.removeEventListener("keydown", key);
  }, []);
  function version(doc) {
    setTarget(doc);
    show("New version");
  }
  function replace(doc, newFile) {
    const next = {
      ...newFile,
      id: doc.id,
      name: doc.name,
      version: doc.version + 1,
      older: [doc, ...(doc.older || [])],
    };
    const updated = docs.map((d) => (d === doc ? next : d));
    const events = [];
    const refreshed = chats.map((c) => ({
      ...c,
      turns: c.turns.map((t) => {
        if (!t.ids.includes(doc.id)) return t;
        const hits = lookup(
          t.question,
          updated.filter((d) => t.ids.includes(d.id)),
        );
        const evidence = (list) =>
          JSON.stringify(
            list.filter((h) => h.doc.id === doc.id).map((h) => h.line),
          );
        if (evidence(hits) === evidence(t.hits)) return { ...t, hits };
        events.push({
          id: crypto.randomUUID(),
          question: t.question,
          chat: c.id,
          before: t.hits.filter((h) => h.doc.id === doc.id),
          after: hits.filter((h) => h.doc.id === doc.id),
          doc: next,
        });
        return { ...t, hits, previous: t.hits };
      }),
    }));
    change({
      docs: updated,
      chats: refreshed,
      updates: [...events, ...updates],
    });
    navigate("Updates");
    notify(
      events.length
        ? events.length + " answers changed after rechecking"
        : "Rechecked · No matching answers changed",
    );
  }
  async function upload(files) {
    if (!files.length) return;
    wait("Reading documents…");
    try {
      const added = [];
      for (const file of files) added.push(await readFile(file));
      if (modal === "New version") return replace(target, added[0]);
      if (
        new Set([...added, ...docs].map((d) => d.name.toLowerCase())).size !==
        added.length + docs.length
      )
        throw Error("Duplicate name. Use New version in the library.");
      change({ docs: [...added, ...docs], selected: added.map((d) => d.id) });
      navigate("Home");
      notify("Ready · Ask about your selection");
    } catch (error) {
      notify(error.message);
    } finally {
      wait("");
    }
  }
  const matches = (s) => s.toLowerCase().includes(search.toLowerCase());
  const showFile = (doc) => {
    show("");
    open({ doc, index: 0 });
  };
  const [left, right] = pair.map((id) => docs.find((d) => d.id === id));
  const rows = left && right ? differences(left, right) : [];
  const fileList = (list) => (
    <div className="files">
      {list.map((doc) => (
        <div className="file" key={doc.id}>
          <button className="filename" onClick={() => showFile(doc)}>
            <FileIcon doc={doc} />
            <span>
              {doc.name}
              <small>
                {doc.pages.length}{" "}
                {doc.text
                  ? "section"
                  : doc.pages.length === 1
                    ? "page"
                    : "pages"}{" "}
                · v{doc.version}
              </small>
            </span>
          </button>
          <span className="date">{doc.date}</span>
          <button
            title="Chat with document"
            onClick={() => {
              change({ selected: [doc.id] });
              navigate("Home");
              input.current?.focus();
            }}
          >
            <MessageSquare />
          </button>
          <button
            title="Document options"
            onClick={() => {
              setTarget(doc);
              show("Document options");
            }}
          >
            <Ellipsis />
          </button>
        </div>
      ))}
      {!list.length && <p>No documents here yet.</p>}
    </div>
  );
  const composer = (
    <div className="composer">
      <textarea
        ref={input}
        rows="2"
        placeholder="Ask anything about your documents…"
        value={query}
        onChange={(e) => type(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === "Enter" && !e.shiftKey) {
            e.preventDefault();
            ask(query);
          }
        }}
      />
      <div className="row">
        <button title="Attach files" onClick={() => show("Upload")}>
          <Paperclip />
        </button>
        <button className="scope" onClick={() => show("Sources")}>
          <Layers />
          {sources.length === docs.length && docs.length
            ? "All documents"
            : sources.length + " selected"}
          <ChevronDown />
        </button>
        <button
          className="send"
          title="Send question"
          onClick={() => (query.trim() ? ask(query) : input.current.focus())}
        >
          <ArrowUp />
        </button>
      </div>
    </div>
  );
  const links = [
    ["Home", MessageSquare],
    ["Library", Files],
    ["Compare", ArrowLeftRight],
    ["Updates", History],
    ["Saved", Bookmark],
  ];
  return (
    <div className={"app " + (dark ? "dark " : "") + (side ? "toggle" : "")}>
      {side && <div className="scrim" onClick={() => toggle(false)} />}
      <aside className="sidebar">
        <div className="brand">
          <img src="/logo.svg" />
          DocuMind
          <button title="Toggle sidebar" onClick={() => toggle(!side)}>
            <PanelLeft />
          </button>
        </div>
        <button
          className="new"
          onClick={() => {
            navigate("Home");
            setTimeout(() => input.current?.focus(), 0);
          }}
        >
          <SquarePen />
          New chat
          <Plus />
        </button>
        <nav>
          {links.map(([label, Icon]) => (
            <button
              key={label}
              className={view === label ? "active" : ""}
              onClick={() =>
                label === "Compare" ? compare() : navigate(label)
              }
            >
              <Icon />
              {label}
              {label === "Updates" && unread > 0 && <em>{unread}</em>}
            </button>
          ))}
        </nav>
        <div className="label">Recent chats</div>
        <div className="history">
          {chats.map((c) => (
            <button
              key={c.id}
              className={chat === c ? "active" : ""}
              onClick={() => openChat(c)}
            >
              <MessageSquare />
              <span>{c.title}</span>
            </button>
          ))}
        </div>
        <button className="profile" onClick={() => show("Settings")}>
          <i>UY</i>Utkarsh Yadav
          <Settings2 />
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
          <button onClick={() => show("Workspaces")}>
            <Folder />
            {w.name}
            <ChevronDown />
          </button>
          <span className="crumb">/</span>
          <span className="crumb">{view}</span>
          <button
            className="search"
            title="Search"
            onClick={() => {
              filter("");
              show("Search");
            }}
          >
            <Search />
            <kbd>Ctrl K</kbd>
          </button>
          <button className="upload" onClick={() => show("Upload")}>
            <Upload />
            Upload
          </button>
        </header>
        <main className={view === "Chat" ? "thread" : ""}>
          {view === "Home" && (
            <div className="home">
              <div className="hero">
                <Landscape />
                <div className="fade" />
                <div className="welcome">
                  <h1>Welcome back, Utkarsh</h1>
                  <p>What would you like to know?</p>
                </div>
                {composer}
              </div>
              <div className="suggestions">
                <button onClick={() => ask("Summarize my documents")}>
                  <BookOpen />
                  Summarize
                </button>
                <button onClick={() => compare()}>
                  <ArrowLeftRight />
                  Compare documents
                </button>
                <button onClick={() => ask(annual)}>
                  <TriangleAlert />
                  Check leave policies
                </button>
              </div>
              <div className="sectionTitle">
                <h2>Recent documents</h2>
                <button onClick={() => navigate("Library")}>
                  View all <ArrowRight />
                </button>
              </div>
              {fileList(docs.slice(0, 3))}
              {!docs.length && (
                <button className="primary" onClick={() => show("Upload")}>
                  Add your first document
                </button>
              )}
            </div>
          )}
          {view === "Chat" && chat && (
            <>
              <div className="conversation">
                {chat.turns.map((t, i) => (
                  <Answer
                    key={i}
                    turn={t}
                    open={open}
                    compare={compare}
                    notify={notify}
                    save={() =>
                      change({
                        chats: chats.map((c) =>
                          c === chat
                            ? {
                                ...c,
                                turns: c.turns.map((a) =>
                                  a === t ? { ...a, saved: !a.saved } : a,
                                ),
                              }
                            : c,
                        ),
                      })
                    }
                  />
                ))}
                <div className="suggestions">
                  {prompts
                    .filter((p) => p !== chat.turns.at(-1).question)
                    .map((p) => (
                      <button key={p} onClick={() => ask(p)}>
                        {p}
                      </button>
                    ))}
                </div>
                <div ref={end} />
              </div>
              <div className="dock">{composer}</div>
            </>
          )}
          {view === "Library" && (
            <div className="page">
              <h1>Library</h1>
              <p>
                {docs.length} documents in {w.name}
              </p>
              <input
                placeholder="Search documents"
                value={search}
                onChange={(e) => filter(e.target.value)}
              />
              {fileList(docs.filter((d) => matches(d.name)))}
              {docs.find((d) => d.id === "leave" && d.version === 1) && (
                <button
                  className="secondary"
                  onClick={() => version(docs.find((d) => d.id === "leave"))}
                >
                  <RefreshCw />
                  Update Leave Policy
                </button>
              )}
            </div>
          )}
          {view === "Compare" && (
            <div className="page">
              <h1>Compare documents</h1>
              <p>Select two documents to see where their wording differs.</p>
              {docs.length < 2 ? (
                <button className="primary" onClick={() => show("Upload")}>
                  Add documents
                </button>
              ) : (
                <>
                  <div className="pair">
                    {pair.map((id, i) => (
                      <select
                        key={i}
                        value={id}
                        onChange={(e) => {
                          const next = [...pair];
                          next[i] = e.target.value;
                          if (next[0] === next[1]) next[1 - i] = id;
                          setPair(next);
                        }}
                      >
                        {docs.map((d) => (
                          <option key={d.id} value={d.id}>
                            {d.name}
                          </option>
                        ))}
                      </select>
                    ))}
                  </div>
                  <h2>
                    {rows.length}{" "}
                    {rows.length === 1 ? "difference" : "differences"}
                  </h2>
                  {rows.slice(0, 60).map((r, i) => (
                    <article key={i}>
                      <strong>{r.title}</strong>
                      <div className="pair">
                        {[left, right].map((d) => (
                          <div key={d.id}>
                            {r[d.id] ? (
                              <>
                                {r[d.id].line}
                                <Citation hit={r[d.id]} open={open} />
                              </>
                            ) : (
                              "No matching line"
                            )}
                          </div>
                        ))}
                      </div>
                    </article>
                  ))}
                  {rows.length > 60 && <p>Showing the first 60 differences.</p>}
                  <button
                    className="secondary"
                    onClick={() => {
                      change({ selected: pair });
                      navigate("Home");
                    }}
                  >
                    <MessageSquare />
                    Ask about both
                  </button>
                </>
              )}
            </div>
          )}
          {view === "Updates" && (
            <div className="page">
              <h1>Answer updates</h1>
              <p>
                When you replace a document, related answers are checked again.
              </p>
              {!updates.length && (
                <article>
                  <h2>No changes yet</h2>
                  <p>
                    Upload a new version from your library to check previous
                    answers.
                  </p>
                  {docs.some((d) => d.id === "leave" && d.version === 1) && (
                    <button
                      className="primary"
                      onClick={() =>
                        version(docs.find((d) => d.id === "leave"))
                      }
                    >
                      Try a policy update
                    </button>
                  )}
                </article>
              )}
              {updates.map((u) => (
                <article key={u.id}>
                  <small>
                    {chats.find((c) => c.id === u.chat)?.title} · {u.doc.name} ·
                    v{u.doc.version}
                  </small>
                  <h2>{u.question}</h2>
                  {[u.before, u.after].map((list, i) => (
                    <div key={i} className={"revision r" + i}>
                      <strong>
                        {i ? "Updated evidence" : "Previous evidence"}
                      </strong>
                      {list.length
                        ? list.map((h, n) => (
                            <div key={n}>
                              {h.line}
                              <Citation hit={h} open={open} />
                            </div>
                          ))
                        : "No matching evidence"}
                    </div>
                  ))}
                  <div className="row">
                    <button
                      onClick={() =>
                        openChat(chats.find((c) => c.id === u.chat))
                      }
                    >
                      Open chat
                      <ArrowRight />
                    </button>
                    <button
                      disabled={u.read}
                      onClick={() =>
                        change({
                          updates: updates.map((v) =>
                            v === u ? { ...v, read: true } : v,
                          ),
                        })
                      }
                    >
                      <CheckCheck />
                      {u.read ? "Reviewed" : "Mark reviewed"}
                    </button>
                  </div>
                </article>
              ))}
            </div>
          )}
          {view === "Saved" && (
            <div className="page">
              <h1>Saved answers</h1>
              {!chats.some((c) => c.turns.some((t) => t.saved)) && (
                <p>Use the bookmark below an answer to keep it here.</p>
              )}
              {chats.map((c) =>
                c.turns
                  .filter((t) => t.saved)
                  .map((t, i) => (
                    <article key={c.id + i}>
                      <h2>{t.question}</h2>
                      <p>{t.hits[0]?.line}</p>
                      <button onClick={() => openChat(c)}>
                        Open chat
                        <ArrowRight />
                      </button>
                    </article>
                  )),
              )}
            </div>
          )}
        </main>
      </div>
      {preview && (
        <Reader
          key={preview.doc.id + ":" + preview.doc.version + ":" + preview.index}
          hit={preview}
          close={() => open(null)}
        />
      )}
      {modal && (
        <div
          className="backdrop"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget && !busy) show("");
          }}
        >
          <div className="modal" role="dialog" aria-label={modal}>
            <div className="bar">
              <h2>{modal}</h2>
              <button disabled={!!busy} title="Close" onClick={() => show("")}>
                <X />
              </button>
            </div>
            {modal === "Workspaces" && (
              <>
                {spaces.map((s, i) => (
                  <button
                    key={i}
                    onClick={() => {
                      setSpace(i);
                      navigate("Home");
                    }}
                  >
                    <Folder />
                    {s.name}
                    {i === space && <Check />}
                  </button>
                ))}
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    const name = e.target.elements.name.value.trim();
                    if (name) {
                      setSpaces([...spaces, workspace(name)]);
                      setSpace(spaces.length);
                      navigate("Home");
                    }
                  }}
                >
                  <input
                    name="name"
                    placeholder="New workspace name"
                    required
                    maxLength={25}
                  />
                  <button className="primary">Create workspace</button>
                </form>
              </>
            )}
            {modal === "Settings" && (
              <>
                <button onClick={() => theme(!dark)}>
                  {dark ? <Sun /> : <Moon />}
                  {dark ? "Light" : "Dark"} appearance
                </button>
                <button
                  onClick={() => {
                    location.assign("/");
                    show("");
                  }}
                >
                  <ArrowRight />
                  Welcome &amp; sign in
                </button>
                <p>
                  Frontend preview · Files and conversations stay in this tab
                  until you refresh. Answers use sample rules and text matching.
                </p>
                <button
                  onClick={() => {
                    setSpaces([initial]);
                    setSpace(0);
                    navigate("Home");
                  }}
                >
                  Reset workspace preview
                </button>
              </>
            )}
            {modal === "Sources" && (
              <>
                <p>Choose which documents to ask.</p>
                {docs.map((d) => (
                  <label key={d.id}>
                    <input
                      type="checkbox"
                      checked={selected.includes(d.id)}
                      onChange={(e) =>
                        change({
                          selected: e.target.checked
                            ? [...selected, d.id]
                            : selected.filter((id) => id !== d.id),
                        })
                      }
                    />
                    {d.name}
                  </label>
                ))}
                <button onClick={() => show("Upload")}>
                  <Plus />
                  Add documents
                </button>
                <button
                  className="primary"
                  disabled={!selected.length}
                  onClick={() => show("")}
                >
                  Done
                </button>
              </>
            )}
            {modal === "Search" && (
              <>
                <input
                  autoFocus
                  placeholder="Find documents and conversations"
                  value={search}
                  onChange={(e) => filter(e.target.value)}
                />
                {docs
                  .filter((d) => matches(d.name))
                  .map((d) => (
                    <button key={d.id} onClick={() => showFile(d)}>
                      <FileText />
                      {d.name}
                    </button>
                  ))}
                {chats
                  .filter((c) => matches(c.title))
                  .map((c) => (
                    <button key={c.id} onClick={() => openChat(c)}>
                      <MessageSquare />
                      {c.title}
                    </button>
                  ))}
              </>
            )}
            {modal === "Document options" && (
              <>
                <p>{target.name}</p>
                <button onClick={() => showFile(target)}>
                  <BookOpen />
                  Read document
                </button>
                <button onClick={() => version(target)}>
                  <FileUp />
                  Upload new version
                </button>
                {target.older?.map((d) => (
                  <button key={d.version} onClick={() => showFile(d)}>
                    <History />
                    View version {d.version}
                  </button>
                ))}
                <button onClick={() => show("Remove document")}>
                  <Trash2 />
                  Remove
                </button>
              </>
            )}
            {modal === "Remove document" && (
              <>
                <p>
                  Remove {target.name} and its related chats and updates from
                  this workspace?
                </p>
                <button
                  className="primary"
                  onClick={() => {
                    const kept = chats.filter(
                      (c) => !c.turns.some((t) => t.ids.includes(target.id)),
                    );
                    change({
                      docs: docs.filter((d) => d !== target),
                      selected: selected.filter((id) => id !== target.id),
                      chats: kept,
                      updates: updates.filter((u) =>
                        kept.some((c) => c.id === u.chat),
                      ),
                    });
                    navigate("Library");
                  }}
                >
                  Remove document
                </button>
              </>
            )}
            {["Upload", "New version"].includes(modal) && (
              <>
                {modal === "New version" && (
                  <p>
                    Replace {target.name}. Earlier versions will stay available.
                  </p>
                )}
                <label
                  className="drop"
                  onDragOver={(e) => e.preventDefault()}
                  onDrop={(e) => {
                    e.preventDefault();
                    if (!busy) upload([...e.dataTransfer.files]);
                  }}
                >
                  <input
                    type="file"
                    hidden
                    disabled={!!busy}
                    accept=".pdf,.txt,.md"
                    multiple={modal === "Upload"}
                    onChange={(e) => upload([...e.target.files])}
                  />
                  <FileUp />
                  {busy || "Drop files here or browse"}
                  <small>PDF, TXT or Markdown · Up to 10 MB</small>
                </label>
                {modal === "New version" &&
                  target.id === "leave" &&
                  target.version === 1 && (
                    <button
                      className="primary"
                      disabled={!!busy}
                      onClick={() => replace(target, nextPolicy)}
                    >
                      Use sample revision · 21 to 24 days
                    </button>
                  )}
                <p>
                  Session only. This preview finds matching passages in readable
                  text.
                </p>
              </>
            )}
          </div>
        </div>
      )}
      {toast && (
        <div className="toast" role="status">
          {toast}
        </div>
      )}
    </div>
  );
}
