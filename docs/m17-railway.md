# M17 · Railway deployment

The existing Railway service serves the API Review project. Its public URL responded with HTTP 200 and its health endpoint returned UP. The document workspace requires a separate deployment configuration.

## Build from GitHub

Use the repository root, set `RAILWAY_DOCKERFILE_PATH=Dockerfile.cloud` and configure `/api/v1/health` as the health check. The Dockerfile bundles the React interface and Spring API into one container. Build the same image locally with `docker build -f Dockerfile.cloud -t documind-cloud .`. [Railway Dockerfiles](https://docs.railway.com/builds/dockerfiles)

Set `SPRING_PROFILES_ACTIVE` to `cloud,ollama` for an independently hosted Ollama instance or `cloud,openai` for an authorized hosted OpenAI API. Supply MySQL credentials, a persistent Qdrant endpoint and the corresponding model configuration through service variables. The cloud profile expects a persistent mount at `/app/uploads`. Keep the database, vector store and any private inference service on trusted networking.

## Budget gate

Railway Free currently allows up to three services, 0.5 GB RAM per service, one 0.5 GB volume and $5 monthly usage. Containers sleep on inactivity and stop when credits run out. The current local Java and MySQL processes were observed above the free memory ceiling. The existing Railway workspace showed plan class Hobby with an inactive customer, no paid subscription and a trial deployment. There was no configured workspace usage cap. This does not verify a recurring ₹0 configuration for the full app. [Railway Free Plan](https://docs.railway.com/pricing/free-plan)

The production service was left in place. A full-app rollout requires a verified free allocation for persistence and remote inference, plus a run under the actual host memory cap. Validate account sign-in, a queued upload, cited chat, private PDF access and persistence across a restart before sharing a workspace URL.

The GitHub-ready Docker image built successfully. A local browser test through the container verified registration, session sign-in, PDF upload, cited chat, PDF preview and theme at 320 px. The sample route served the same React shell. This run used local MySQL, Qdrant and Ollama.
