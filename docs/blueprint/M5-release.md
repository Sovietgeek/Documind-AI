# M5 · Release rehearsal

The current target is a single private machine. Public Java hosting, DNS, TLS provisioning and billing are not configured by these files. The separate browser demo has not changed.

## Repeat the local checks

Run from the repository root with Docker Desktop and Ollama available. Test MySQL and Qdrant run on their own Compose project. The accounts edition uses separate private volumes. Keep credentials out of version control.

~~~powershell
docker compose up -d --wait
.\mvnw.cmd package
docker compose stop mysql qdrant
.\start-accounts.ps1
.\checks\preflight.ps1
node checks/source-explorer.cjs
node checks/knowledge.cjs --dashboard --evaluate --cleanup
node checks/report.cjs
~~~

The browser scripts require Playwright with Chromium, found through the normal package resolver or PLAYWRIGHT_PATH. They create synthetic accounts. The cleanup option tests Cancel, deletes one fixture PDF and its linked answers, waits for cleanup, asks eight previously unused questions about a separate fictional delivery guide, then deletes the test project and checks that the other PDF remains. It leaves that test account and one sample PDF. The dashboard screenshot is saved to target/m5-dashboard.png. The 40-question diagnostic writes synthetic evidence under target and a Markdown report in this folder.

## Staging configuration

The optional compose.staging.yaml is an overlay for compose.demo.yaml. Validate with the preflight script. It sets the accounts profile, HTTP-only secure session cookies, an isolated temporary directory, read-only app root, reduced privileges and bounded application logs. It keeps the app bound to host loopback. Secure cookies require an HTTPS front end. Do not switch the local HTTP demo to this overlay.

Before serving external traffic, use a separate Compose project, fresh private configuration and volumes, a distinct host port, a trusted TLS proxy, restricted ingress and an admission policy for registration. Verify Ollama reachability from that environment. Test backup restore for MySQL, Qdrant and uploaded files together. Avoid an exposed model port. Check account volume, import failures, cleanup backlog and storage growth. The overlay has been configuration-checked only. No staging server has been provisioned.

## Recovery

- If submissions return 429, respect Retry-After. Check usage before adjusting limits.
- If an import fails, inspect the job message. Correct invalid inputs. For a transient service failure, check database connectivity and the attempt count before resubmitting.
- If cleanup retries remain visible, check storage permissions and Qdrant availability. Leave the cleanup rows intact so pending work can retry.
- If a release fails, stop accepting writes, preserve the current volumes and restore a compatible backup into a separate environment. Validate migration level, project access and sample evidence before switching traffic. Keep the app version that understands pending cleanup records until they drain.
- Model unavailability should yield labelled search results or a rule-based drift draft. Test service interruptions on a disposable stack. Do not use a real customer account for failure tests.
