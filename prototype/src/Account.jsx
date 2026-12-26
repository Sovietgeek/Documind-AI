import React, { useEffect, useState } from "react";
import { ArrowLeft, ArrowRight } from "lucide-react";
import { authenticate, session } from "./api";
import Workspace from "./Workspace";
import Welcome from "./Welcome";

import { ThemeButton } from "./ThemeButton";
function Credentials({ create, back, enter }) {
  const [error, report] = useState("");
  const [busy, setBusy] = useState(false);
  async function submit(event) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    setBusy(true);
    report("");
    try {
      enter(
        await authenticate(data.get("email"), data.get("password"), create),
      );
    } catch (e) {
      report(e.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="entry">
      <form className="modal" onSubmit={submit}>
        <button disabled={busy} type="button" onClick={back}>
          <ArrowLeft />
          Back
        </button>
        <h1>{create ? "Create account" : "Sign in"}</h1>
        <p>
          {create
            ? "Start a private document library."
            : "Open your documents and previous answers."}
        </p>
        <label htmlFor="email">Email</label>
        <input
          id="email"
          name="email"
          type="email"
          required
          autoComplete="username"
          maxLength={255}
        />
        <label htmlFor="password">Password</label>
        <input
          id="password"
          type="password"
          name="password"
          required
          minLength={create ? 12 : 1}
          maxLength={72}
          autoComplete={create ? "new-password" : "current-password"}
        />
        {create && <small>Use at least 12 characters, up to 72 bytes.</small>}
        {error && <p role="alert">{error}</p>}
        <button className="primary" disabled={busy}>
          {busy ? "Please wait…" : create ? "Create account" : "Sign in"}
          <ArrowRight />
        </button>
      </form>
    </main>
  );
}

export default function Account() {
  const [dark, setDark] = useState(
    () => localStorage.getItem("theme") === "dark",
  );
  const [email, enter] = useState(null);
  const [screen, show] = useState("loading");
  const [error, report] = useState("");
  const theme = {
    dark,
    toggle: () => {
      localStorage.setItem("theme", dark ? "light" : "dark");
      setDark(!dark);
    },
  };
  useEffect(() => {
    let active = true;
    session()
      .then((user) => {
        if (active) enter(user);
      })
      .catch(() => {
        if (active)
          report(
            "Document service unavailable. Check the local server and reload.",
          );
      })
      .finally(() => {
        // A slow session check must not close a form the visitor has already opened.
        if (active)
          show((current) => (current === "loading" ? "Welcome" : current));
      });
    return () => {
      active = false;
    };
  }, []);
  function exit() {
    enter(null);
    show("Sign in");
    report("");
  }
  if (email) return <Workspace email={email} exit={exit} theme={theme} />;
  return (
    <div className={"app start " + (dark ? "dark" : "")}>
      <header>
        <div className="brand">
          <img src="/logo.svg" />
          DocuMind
        </div>
        <ThemeButton {...theme} />
        <button onClick={() => show("Sign in")}>Sign in</button>
        <button className="primary" onClick={() => show("Create account")}>
          Get started
        </button>
      </header>
      {error && <p role="alert">{error}</p>}
      {screen === "loading" ? (
        <main className="entry">Opening workspace…</main>
      ) : screen === "Welcome" ? (
        <Welcome enter={() => location.assign("/sample")} />
      ) : (
        <Credentials
          key={screen}
          create={screen === "Create account"}
          back={() => show("Welcome")}
          enter={enter}
        />
      )}
    </div>
  );
}
