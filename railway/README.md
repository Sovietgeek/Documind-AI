# Railway route checker

Use this service for a short review of public snippets. It parses Java 21 and Markdown on the server. The browser groups distinct HTTP method and path pairs and displays line numbers. An alias can produce a legitimate difference. Unsupported mappings need manual review.

The service has no accounts, persistent storage, PDF ingestion or model calls. Those features remain in the [full application](../README.md). Keep private source out of this public demo.

## Build and run in PowerShell

Run from the repository root with Java 21 and Docker available.

~~~powershell
./railway/package.ps1
docker build -t documind-review:local railway/target/bundle
docker run --rm -d --name documind-review --memory=512m --cpus=1 -e PORT=8093 -p 127.0.0.1:8093:8093 documind-review:local
node checks/railway.cjs
docker stop documind-review
~~~

The browser test needs Playwright with Chromium. It also accepts an HTTPS service URL as its first argument. The server accepts URL-encoded POST requests at /review with controller and guide fields, each up to 12,000 characters. GET /health returns UP.

## Deploy

Verify the selected Railway workspace is on Free or its no-card trial and check available usage before deploying. Choose a dedicated project. Upload only the package directory with the CLI from the repository root.

~~~powershell
railway up railway/target/bundle --path-as-root --no-gitignore --project PROJECT_ID --service SERVICE_ID
~~~

The package contains exactly review.jar, Dockerfile and railway.toml. The root Dockerfile builds the separate accounts app. Use the generated Railway domain and verify /health and the review flow after deployment. A sleeping instance can take time to start. Exhausted monthly usage can interrupt service.
