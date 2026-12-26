// Only the CSRF token lives in memory. The browser manages Spring's HttpOnly session.
let csrf;
export class SessionExpired extends Error {}

export async function session() {
  const res = await fetch("/api/v1/session", { cache: "no-store" });
  if (!res.ok) throw Error("Cannot reach the document service.");
  const data = await res.json();
  csrf = data.csrf;
  return data.email;
}

async function request(path, { body, binary = false } = {}) {
  const headers = {};
  if (body) {
    headers["X-CSRF-TOKEN"] = csrf;
    if (!(body instanceof FormData)) {
      headers["Content-Type"] = "application/json";
      body = JSON.stringify(body);
    }
  }
  const res = await fetch("/api/v1" + path, {
    method: body ? "POST" : "GET",
    headers,
    body,
    redirect: "manual",
    cache: "no-store",
  });
  if (
    res.type === "opaqueredirect" ||
    res.status === 401 ||
    res.status === 403
  ) {
    throw new SessionExpired("Please sign in again.");
  }
  if (!res.ok) {
    const problem = await res.json().catch(() => ({}));
    const fallback =
      res.status === 409
        ? "This item already exists."
        : res.status === 413
          ? "The file is too large."
          : "Request failed. Please retry.";
    throw Error(problem.detail || fallback);
  }
  if (binary) return res.blob();
  if (res.status !== 201 && res.status !== 204) return res.json();
  return res.headers.get("content-type")?.includes("json") ? res.json() : null;
}

export async function authenticate(email, password, create) {
  await session();
  const username = email.trim().toLowerCase();
  if (create)
    await request("/register", { body: { email: username, password } });
  // Login is handled by Spring Security. A redirect alone also occurs for bad passwords.
  // Re-read the principal to confirm identity and get the rotated CSRF token.
  const response = await fetch("/login", {
    method: "POST",
    redirect: "manual",
    headers: { "X-CSRF-TOKEN": csrf },
    body: new URLSearchParams({ username, password }),
  });
  if (response.status === 429)
    throw Error("Too many sign-in attempts. Wait a minute and try again.");
  if (response.status === 403) throw Error("Session expired. Try again.");
  const signedIn = await session();
  if (signedIn !== username) throw Error("Check your email and password.");
  return signedIn;
}

export async function logout() {
  const response = await fetch("/logout", {
    method: "POST",
    redirect: "manual",
    headers: { "X-CSRF-TOKEN": csrf },
  });
  if (response.status >= 400 && (await session()))
    throw Error("Sign out failed. Please retry.");
  csrf = undefined;
}

export function asDocument(data) {
  return {
    id: data.id,
    name: data.originalFilename,
    pageCount: data.pageCount,
    status: data.status,
    date: new Date(data.createdAt).toLocaleDateString("en-GB", {
      day: "numeric",
      month: "short",
    }),
  };
}

export async function library() {
  const docs = [];
  let page = 0;
  while (true) {
    const batch = await request("/documents?size=100&page=" + page);
    docs.push(...batch.content.map(asDocument));
    if (++page >= batch.totalPages) return docs;
  }
}

const tasksPath = (id) => "/projects/" + id + "/pdf-tasks";
export const taskInbox = (id) => request(tasksPath(id));
export const markRead = (id, task) =>
  request(tasksPath(id) + "/" + task + "/read", { body: {} });
export function submitPdf(id, file, previousId) {
  const body = new FormData();
  body.append("file", file);
  if (previousId) body.append("previousId", String(previousId));
  return request(tasksPath(id), { body });
}

export const original = (id) =>
  request("/documents/" + id + "/original", { binary: true });

// The existing project stores answer history. PDF access is independently owner-scoped.
export async function personalProject() {
  const projects = await request("/projects");
  const name = "Personal documents";
  return (
    projects.find((p) => p.name === name) ??
    (await request("/projects", { body: { name } }))
  );
}
export const threadsFor = (id) => request("/projects/" + id + "/threads");
export const threadFor = (id, thread) =>
  request("/projects/" + id + "/threads/" + thread);

export const askPdfs = (id, question, documents, previous, compare) =>
  request("/projects/" + id + "/questions", {
    body: {
      question,
      documents,
      threadId: previous?.threadId,
      afterTurn: previous?.turnNumber,
      compare,
    },
  });

export const versionsFor = (id) => request("/projects/" + id + "/versions");
export const reportFor = (id, current) =>
  request("/projects/" + id + "/versions/" + current);
export const retryTask = (id, task) =>
  request(tasksPath(id) + "/" + task + "/retry", { body: {} });
