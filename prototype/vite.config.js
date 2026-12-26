import { defineConfig } from "vite";

// Same-origin requests keep the Spring session cookie out of JavaScript.
// Only forward backend paths. Vite still serves all React views and assets.
const backend = "http://127.0.0.1:8081";
const proxy = Object.fromEntries(
  ["/api/", "/login", "/logout"].map((path) => [
    path,
    { target: backend, changeOrigin: true, proxyTimeout: 180000 },
  ]),
);
export default defineConfig({
  server: { host: "127.0.0.1", port: 5187, strictPort: true, proxy },
  preview: { proxy },
});
