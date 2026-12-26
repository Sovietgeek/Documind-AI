import React, { lazy, Suspense } from "react";
import { createRoot } from "react-dom/client";
import "./style.css";
import Account from "./Account";

// Guest data and examples must never be mixed into a signed-in user's library.
const SampleWorkspace = lazy(() => import("./SampleWorkspace"));
createRoot(document.getElementById("root")).render(
  <Suspense fallback={<div className="empty">Opening documents…</div>}>
    {location.pathname === "/sample" ? <SampleWorkspace /> : <Account />}
  </Suspense>,
);
