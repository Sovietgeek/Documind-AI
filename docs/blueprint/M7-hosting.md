# M7.6 | Hosting the Java review service

[Watch the recorded run](DocuMind-review.webm) · [Try the browser walkthrough](https://documind-knowledge-desk.evergreenheron256.chatgpt.site/review.html)

The 30-second recording uses a synthetic account and Atlas data on a local Java installation. It shows route pairing, confirmation, an Ollama explanation, Markdown export and a corrected second release. The public walkthrough runs browser fixtures. The backend has no public deployment yet.

## Sizing evidence

One warm developer-machine observation, with no concurrent benchmark traffic, gave these values.

| Component | Observation |
|---|---|
| Java app | 640.5 MiB in Docker |
| MySQL | 551 MiB in Docker, 247 MB volume |
| Qdrant | 305.9 MiB in Docker, 1.029 GB volume |
| Ollama chat | 2.9 GB loaded, split between CPU and GPU |
| Ollama embeddings | 335 MB loaded on GPU |

Reproduce with `docker stats --no-stream`, `docker system df -v` and `ollama ps` after a chat and embedding request. CPU-only latency, peak RAM and multiple concurrent users need separate measurement on the target machine. Budget space for images, models, database growth, uploads and backups.

## Free hosting decision

| Provider | Constraint |
|---|---|
| [Render](https://render.com/docs/free) | Free web services sleep after 15 minutes of inactivity and cannot attach a persistent disk. |
| [Railway](https://docs.railway.com/pricing/plans) | The free service memory ceiling of 0.5 GB is below the observed app footprint. |
| [Hugging Face Spaces](https://huggingface.co/docs/hub/spaces-storage) | Default disk is ephemeral. Losing MySQL, files and vectors would break saved reviews. |
| [Oracle Cloud Always Free](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm) | A candidate if quota and regional capacity are available. The documented A1 allowance is 1,500 OCPU-hours and 9,000 GB-hours monthly. Idle instances can be reclaimed. |

Use only an existing free allocation or a server already available at no incremental charge. A single 2 OCPU, 12 GB ARM machine running for 744 hours consumes 1,488 OCPU-hours and 8,928 GB-hours. This assumes the whole allowance is unused. Verify the actual tenancy, block volume, networking and egress allowances first. Stop if the console shows a charge, requires upgrading or relies on expiring trial credits. [Oracle sign-up](https://www.oracle.com/cloud/free/faq/) may involve card verification and a temporary authorization hold. No account was created or upgraded for this project.

## Single-VM runbook

This is a restricted portfolio deployment of the PDF workspace. Use synthetic data for recruiter walkthroughs. The deployment needs a Linux Docker host, current Docker Compose supporting `!reset`, and a DNS hostname pointing to the host. Allow inbound TCP 80 and 443 for Caddy, restrict administrative access, and keep every application and data port private.

1. Clone the GitHub release branch to the VM. Docker builds the React interface and Java API from the checkout. Keep local environment files out of the transfer.
2. Generate a long unique database password with `openssl rand -hex 32`. Run `docker run --rm -it caddy:2-alpine caddy hash-password` interactively for a separate reviewer password. Store the password privately. Put only the resulting hash in the environment file.
3. Create `.env.vm.local` with owner-only permissions (`chmod 600 .env.vm.local`). Substitute actual values below. Keep the single quotes around the hash so Compose preserves dollar signs.

~~~dotenv
DEMO_DB_PASSWORD=REPLACE_WITH_RANDOM_HEX
REVIEW_HOST=REPLACE_WITH_YOUR_DNS_HOSTNAME
REVIEW_HASH='REPLACE_WITH_BCRYPT_HASH'
~~~

4. Run `sh deploy/vm.sh check`, then `sh deploy/vm.sh start`. The script downloads both models into a named volume before starting the Java service. Caddy manages HTTPS. The first request requires the gateway username `reviewer` and its password. Spring sign-in is separate.
5. Check `sh deploy/vm.sh status`. With the actual HTTPS hostname, verify `curl -I https://HOST/api/v1/health` challenges anonymous clients and `curl -u reviewer https://HOST/api/v1/health` returns UP. Never disable certificate checks on a public host.
6. Register a test account, upload the bundled sample PDF, ask a question and open its cited page. Restart the services and verify the account can still read the saved document and answer. Keep encrypted off-machine backups of the database, uploads and vectors before updates. `sh deploy/vm.sh stop` stops services and retains volumes. Stopping containers does not release a cloud allocation.

## Oracle Always Free sizing

Run `node checks/oci.cjs` from the repository root with Docker Buildx. It checks registry manifests for Linux ARM64 and estimates a 31-day month for one A1 VM with 2 OCPUs, 12 GB RAM and a 50 GB boot disk. It cannot read account usage or reserve capacity.

Before launching, check the home region, existing and month-to-date usage, boot and block volumes, and the [current free allowances](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm). The proposed VM leaves only 12 OCPU-hours and 72 GB-hours in a full month. Avoid overlapping instances. Use an Always Free eligible image and shape. Stop if any selected resource requires a paid upgrade, trial credits or an uncovered charge.

## What was verified

The deployment overlay was resolved with Compose. Registry manifests listed linux/arm64 for the Java runtime, MySQL, Qdrant, Ollama and Caddy. GitHub Actions checks the merged port, volume and profile configuration with `node checks/vm.cjs`.

The isolated local smoke test ran on amd64 using the cloud and ollama profiles, a separate MySQL schema and Qdrant volume, host Ollama and Caddy with local TLS on loopback. The anonymous health request returned 401 and the reviewer request returned 200 UP. Public DNS, trusted certificates, ARM performance and containerized model loading still require a real VM trial. No availability or production throughput claim is implied.
