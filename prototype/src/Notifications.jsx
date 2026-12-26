import React, { useEffect, useRef, useState } from "react";
import { Bell, Check, X } from "lucide-react";
import {
  taskInbox,
  markRead,
  retryTask,
  submitPdf,
  SessionExpired,
} from "./api";

const stages = {
  QUEUED: "Queued",
  INDEXING: "Indexing PDF…",
  RECHECKING: "Checking saved answers…",
};
const pending = (task) => !!stages[task.state];

// Only one poll at a time. Retain the previous snapshot if a request fails and retry on the next tick.
export function usePdfTasks(project, refresh, exit, onError) {
  const [tasks, setTasks] = useState([]);
  const [notice, notify] = useState("");
  const refreshRef = useRef(refresh);
  refreshRef.current = refresh;
  const wake = useRef(() => {});
  useEffect(() => {
    if (!project) return;
    let cancelled = false,
      timer,
      polling = false,
      again = false;
    let initial = true;
    let previous = new Map();
    async function poll() {
      if (cancelled) return;
      if (polling) {
        again = true;
        return;
      }
      polling = true;
      clearTimeout(timer);
      try {
        const items = await taskInbox(project);
        if (cancelled) return;
        const completed = items.filter(
          (task) => !pending(task) && previous.get(task.id) !== task.state,
        );
        if (completed.length) {
          await refreshRef.current(completed, initial);
          if (cancelled) return;
          const latest = completed.find((task) => !task.seen);
          if (latest) notify(latest.filename + " · " + latest.message);
        }
        initial = false;
        setTasks(items);
        previous = new Map(items.map((task) => [task.id, task.state]));
      } catch (error) {
        if (error instanceof SessionExpired) {
          cancelled = true;
          exit();
        } else if (!cancelled) notify("Reconnecting to notifications…");
      } finally {
        polling = false;
        const active = [...previous.values()].some((state) => stages[state]);
        if (!cancelled)
          timer = setTimeout(poll, again ? 0 : active ? 1400 : 7000);
        again = false;
      }
    }
    wake.current = poll;
    poll();
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [project]);
  useEffect(() => {
    if (!notice) return;
    const timer = setTimeout(() => notify(""), 4800);
    return () => clearTimeout(timer);
  }, [notice]);

  function failure(error) {
    if (error instanceof SessionExpired) exit();
    else onError(error.message);
  }
  async function upload(file, previous) {
    notify("Uploading " + file.name + "…");
    try {
      await submitPdf(project, file, previous);
      notify(file.name + " · Queued");
      wake.current();
    } catch (error) {
      notify("");
      failure(error);
    }
  }
  async function read(task) {
    try {
      await markRead(project, task.id);
      wake.current();
    } catch (error) {
      failure(error);
    }
  }
  async function retry(task) {
    try {
      await retryTask(project, task.id);
      notify(task.filename + " · Queued");
      wake.current();
    } catch (error) {
      failure(error);
    }
  }
  return { tasks, notice, upload, read, retry };
}

export default function Notifications({ inbox, onOpen, disabled }) {
  const [open, setOpen] = useState(false);
  const count = inbox.tasks.filter((task) => !task.seen).length;
  return (
    <div
      className="notifications"
      onKeyDown={(e) => {
        if (e.key === "Escape") setOpen(false);
      }}
    >
      <button
        aria-label="Notifications"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
      >
        <Bell />
        {count > 0 && <small>{count}</small>}
      </button>
      {open && (
        <section className="inbox">
          <div className="bar">
            <strong>Notifications</strong>
            <button
              aria-label="Close notifications"
              onClick={() => setOpen(false)}
            >
              <X />
            </button>
          </div>
          {!inbox.tasks.length && <p>No recent uploads</p>}
          {inbox.tasks.map((task) => (
            <div
              className="task"
              key={task.id}
              data-state={task.state}
              data-seen={task.seen}
            >
              <div>
                <strong>{task.filename}</strong>
                <small>{stages[task.state] || task.message}</small>
              </div>
              {task.state === "FAILED" && task.documentId && (
                <button onClick={() => inbox.retry(task)}>Retry</button>
              )}
              {task.state === "DONE" && (
                <button
                  disabled={disabled}
                  onClick={() => {
                    setOpen(false);
                    inbox.read(task);
                    onOpen(task);
                  }}
                >
                  {task.previousId ? "Changes" : "Open"}
                </button>
              )}
              {!pending(task) && !task.seen && (
                <button
                  aria-label="Mark as read"
                  onClick={() => inbox.read(task)}
                >
                  <Check />
                </button>
              )}
            </div>
          ))}
        </section>
      )}
      {inbox.notice && !open && (
        <div className="pdf-notice" role="status">
          {inbox.notice}
        </div>
      )}
    </div>
  );
}
