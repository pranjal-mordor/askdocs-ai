# AskDocs AI — Setup & Deployment Runbook

This is the practical, operational companion to
[`docs/architecture/software-design-document.md`](architecture/software-design-document.md) (which
covers design/architecture). This document covers how to actually run AskDocs AI locally and deploy
it to production, including the real problems encountered deploying V1 and how they were resolved.

---

## A. Prerequisites

| Tool | Version | Needed for |
|---|---|---|
| Java (JDK) | 21 | Backend build/run |
| Maven | any recent 3.x | Backend build/run — **no wrapper is committed to this repo**; use whatever `mvn` is already available on your machine/IDE |
| Node.js / npm | Node 20+ recommended | Frontend build/run |
| PostgreSQL with pgvector | pg17-compatible | Local database (via Docker) or production |
| Docker / Docker Compose | any recent version | Easiest way to run local PostgreSQL + pgvector |
| Git | any | Cloning the repo |
| Railway CLI | latest | Only needed for inspecting/setting production env vars directly (see §J) — not required for day-to-day local development |
| Vercel CLI or Netlify CLI | latest | Optional — the frontend can also be deployed entirely through either platform's web UI |

This project intentionally has **no Dockerfile and no Maven wrapper**. Railway's build system
(Nixpacks) auto-detects the Maven project from `pom.xml` without needing either — see §G for why
neither was added even after hitting a real deployment snag.

---

## B. Repository structure

```
AskDocsAI/
├── backend/                 Spring Boot 4 / Java 21 API
│   ├── src/main/java/com/askdocs/
│   │   ├── ai/               embedding, llm, prompt, retrieval clients + RagAnswerService
│   │   ├── config/           CorsConfig, OpenAiClientConfig
│   │   ├── document/         controller, service, repository, entity, dto, storage, extraction, chunking
│   │   ├── exception/        GlobalExceptionHandler + typed exceptions
│   │   └── health/           GET /api/health
│   ├── src/test/             unit tests + real-Postgres integration tests
│   └── pom.xml
├── frontend/                 React 19 / TypeScript / Vite / Tailwind SPA
│   └── src/
│       ├── components/       layout/, documents/, chat/, workspace/
│       ├── hooks/             useDocuments, useDocumentProcessing, useChat, useBackendHealth
│       ├── services/          httpClient.ts (sole fetch call site) + per-resource services
│       ├── types/api.ts       TypeScript mirrors of the backend DTOs
│       └── utils/
├── docker-compose.yml         local PostgreSQL + pgvector
├── docker/postgres/init-pgvector.sql
├── .env.example                POSTGRES_PASSWORD, OPENAI_API_KEY placeholders (docker-compose/local backend)
├── frontend/.env.example       VITE_API_BASE_URL placeholder
└── docs/
    ├── architecture/software-design-document.md
    └── setup-and-deployment.md   (this file)
```

---

## C. Local setup

```bash
# 1. Clone
git clone https://github.com/pranjal-mordor/askdocs-ai.git
cd askdocs-ai

# 2. Copy env templates and fill in real local values
cp .env.example .env
cp frontend/.env.example frontend/.env
# edit .env: set POSTGRES_PASSWORD and (optionally) OPENAI_API_KEY

# 3. Start PostgreSQL + pgvector
docker compose up -d

# 4. Start the backend (separate terminal)
cd backend
export ASKDOCS_DB_PASSWORD=<the same value you put in .env>
export OPENAI_API_KEY=<your real key, if testing upload/chat>
mvn spring-boot:run

# 5. Start the frontend (separate terminal)
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. `.env` and `frontend/.env` are both gitignored — never commit them.

---

## D. Local environment variables

| Variable | Layer | Notes |
|---|---|---|
| `ASKDOCS_DB_URL`, `ASKDOCS_DB_USERNAME`, `ASKDOCS_DB_PASSWORD` | Backend, runtime | Read by Spring at process start |
| `ASKDOCS_CORS_ALLOWED_ORIGIN` | Backend, runtime | Defaults to `http://localhost:5173` locally |
| `OPENAI_API_KEY` | Backend, runtime | Empty by default; the app boots fine without it, only an actual embedding/chat call needs it |
| `ASKDOCS_EMBEDDING_MODEL`, `ASKDOCS_LLM_MODEL`, `ASKDOCS_RETRIEVAL_TOP_K` | Backend, runtime | Sensible defaults, rarely need overriding locally |
| `ASKDOCS_STORAGE_BASE_PATH` | Backend, runtime | Defaults to `./data/documents`, gitignored |
| `PORT` | Backend, runtime | Defaults to `8080` |
| `VITE_API_BASE_URL` | Frontend, **build-time** | See below |

**`VITE_API_BASE_URL` is a build-time variable, not a runtime one.** Vite substitutes
`import.meta.env.VITE_API_BASE_URL` with a literal string when `vite build` runs, and that string is
baked into the shipped JavaScript bundle. `npm run dev` re-reads it live from `frontend/.env` on every
dev-server restart, which is why local development doesn't feel like this matters — but once you
build a production bundle, changing this value requires **rebuilding**, not restarting a server. This
is the single most common source of confusion when a deployed frontend seems to be misconfigured
(see §O.5).

---

## E. Backend configuration

The actual `application.properties`, annotated:

```properties
spring.application.name=askdocs-api
server.port=${PORT:8080}

spring.servlet.multipart.max-file-size=25MB
spring.servlet.multipart.max-request-size=30MB

askdocs.storage.local.base-path=${ASKDOCS_STORAGE_BASE_PATH:./data/documents}

spring.datasource.url=${ASKDOCS_DB_URL:jdbc:postgresql://localhost:5432/askdocs}
spring.datasource.username=${ASKDOCS_DB_USERNAME:askdocs}
spring.datasource.password=${ASKDOCS_DB_PASSWORD}
spring.jpa.hibernate.ddl-auto=${ASKDOCS_JPA_DDL_AUTO:update}
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect

askdocs.cors.allowed-origin=${ASKDOCS_CORS_ALLOWED_ORIGIN:http://localhost:5173}

askdocs.openai.api-key=${OPENAI_API_KEY:}
askdocs.embedding.model=${ASKDOCS_EMBEDDING_MODEL:text-embedding-3-small}
askdocs.llm.model=${ASKDOCS_LLM_MODEL:gpt-4o-mini}
askdocs.retrieval.top-k=${ASKDOCS_RETRIEVAL_TOP_K:5}
```

Everything production-sensitive is already externalized with a local-safe default (except
`ASKDOCS_DB_PASSWORD`, which has no default at all and is required everywhere). `ASKDOCS_JPA_DDL_AUTO`
defaults to `update`, which auto-creates/updates the `documents` and `document_chunks` tables on
boot — see §F for why that's not the same as creating the pgvector extension.

---

## F. Database — pgvector

Hibernate (`ddl-auto=update`) creates and updates **application tables**. It does **not**, and
cannot, create the **pgvector extension itself** — that's a database-level prerequisite that has to
already be satisfied before the backend's first boot against a given database.

**Verify the extension is present:**
```sql
SELECT extname, extversion
FROM pg_extension
WHERE extname = 'vector';
```
An empty result means it isn't enabled yet.

**Enable it (if needed):**
```sql
CREATE EXTENSION IF NOT EXISTS vector;
```

Locally, `docker-compose.yml` mounts `docker/postgres/init-pgvector.sql` (which runs exactly that
`CREATE EXTENSION` statement) into Postgres's `docker-entrypoint-initdb.d/`, so it runs automatically
the first time the container initializes its data volume. In production this doesn't happen
automatically unless the Postgres provisioning path guarantees it — see §H and §O.3 for what
actually happened deploying this project's own Railway database.

---

## G. Railway backend deployment

**Actual deployment topology:**
```
Browser
  ↓
Vercel frontend
  ↓
Railway Spring Boot backend
  ↓
Railway PostgreSQL + pgvector
  ↓
OpenAI API
```

**Railway service configuration used:**
- Repository: `pranjal-mordor/askdocs-ai`
- Service name: `askdocs-ai`
- Environment: `production`
- **Root directory: `backend`** — see the monorepo issue below, this is the fix
- Runtime: Java 21, built and run via Maven (`spring-boot-maven-plugin` produces the executable jar)
- Railway's Nixpacks builder auto-detects the Maven project from `pom.xml` and handles the
  build/start commands itself — **no Dockerfile and no Maven wrapper were added**, because none were
  actually required once the root directory was set correctly. Don't add either preemptively; only
  reach for a Dockerfile if Nixpacks auto-detection genuinely fails.
- `PORT`: supplied automatically by Railway at runtime; the backend already reads it via
  `server.port=${PORT:8080}`, so no manual port configuration is needed on the Railway side.

### The monorepo root-directory issue (actually encountered)

This repository contains both `backend/` and `frontend/` at the root. Railway's first build attempt,
pointed at the repository root, failed with:

```
Script start.sh not found
Railpack could not determine how to build the app.
```

Railway was trying to build/run the repo root as a single project and had no Java/Maven project to
detect there (and no `start.sh`, which is a different runtime's convention entirely — not something
this project uses or needs). **The fix**: set the Railway service's root directory explicitly to
`backend`. Once Railway's build context was scoped to `backend/`, it correctly found `pom.xml`,
detected a Maven/Java project via Nixpacks, and built/started it without any further configuration.

---

## H. Railway PostgreSQL

- Provision Railway's **PostgreSQL + pgvector** offering (Railway provides this as a distinct
  template/service option) rather than a plain Postgres instance that may not have the extension
  available at all.
- Railway Postgres services are reachable from other services in the same project via **private
  networking**, using an internal hostname (something like `postgres.railway.internal`) rather than a
  public host. Use the **internal/private** connection details from the Railway backend service, not
  a public/proxy hostname — the backend and database are meant to talk to each other inside Railway's
  network, not over the public internet.
- Railway exposes the actual host/port/user/password/database name as its own reference variables on
  the Postgres service; `ASKDOCS_DB_URL` should be built from those (see §I) — never hand-type a
  guessed hostname.
- Database credentials and the exact internal hostname are **deployment-specific and never written
  down in this document** — always pull the live values from Railway itself (dashboard or CLI, §J),
  never from a doc that can go stale or leak.
- pgvector: confirmed via the query in §F. If Railway's own template doesn't already guarantee it,
  run the `CREATE EXTENSION` statement once before the backend's first real boot against that
  database (§F, §O.3).

Example `ASKDOCS_DB_URL` **shape** (placeholders only — never a real value):
```
jdbc:postgresql://<railway-internal-postgres-host>:5432/<database-name>
```

---

## I. Railway environment variables (backend)

Actual variables the backend reads, with **placeholders only** — none of these are real values:

| Variable | Example / placeholder |
|---|---|
| `ASKDOCS_DB_URL` | `jdbc:postgresql://<railway-internal-postgres-host>:5432/<database>` |
| `ASKDOCS_DB_USERNAME` | `<railway-postgres-username>` |
| `ASKDOCS_DB_PASSWORD` | `<railway-postgres-password>` |
| `ASKDOCS_CORS_ALLOWED_ORIGIN` | `https://<frontend-domain>` |
| `ASKDOCS_EMBEDDING_MODEL` | `text-embedding-3-small` (matches the code default — only override if you actually want a different model) |
| `ASKDOCS_JPA_DDL_AUTO` | `update` |
| `ASKDOCS_LLM_MODEL` | `gpt-4o-mini` (matches the code default) |
| `ASKDOCS_RETRIEVAL_TOP_K` | `5` (matches the code default) |
| `ASKDOCS_STORAGE_BASE_PATH` | `./data/documents` (matches the code default; only relevant if you've attached a persistent volume at a different mount path) |
| `OPENAI_API_KEY` | `<your real OpenAI key, set only in Railway, never in this repo>` |

And on the frontend hosting platform (build-time, not backend):

| Variable | Example |
|---|---|
| `VITE_API_BASE_URL` | `https://<backend-domain>` |

`ASKDOCS_EMBEDDING_MODEL`, `ASKDOCS_JPA_DDL_AUTO`, `ASKDOCS_LLM_MODEL`, and `ASKDOCS_RETRIEVAL_TOP_K`
already match their code defaults — they only need to be explicitly set on Railway if you want a
value different from the default; otherwise the code's own default applies with no configuration at
all. Everything else in the table is deployment-specific and must be set. **No real secret is written
anywhere in this document or committed to this repository.**

---

## J. Railway CLI

The Railway CLI was genuinely useful during this project's deployment because Railway's web UI
appeared, at least once, to retain a stale environment variable value after an edit — the CLI gave a
reliable way to directly inspect and set the actual values the running service had.

```bash
# authenticate
railway login

# link this local checkout to the Railway project/service
railway link

# inspect the variables the linked service actually has right now
railway variable list

# set (or correct) a variable
railway variable set ASKDOCS_CORS_ALLOWED_ORIGIN=https://<frontend-domain>
```

(Depending on your installed Railway CLI version, the variable subcommand may be `variable` or
`variables` — check `railway --help` if a command above isn't recognized.) Never paste a real
`OPENAI_API_KEY` or database password into a shared terminal history, script, or commit — set secrets
interactively or from a local, gitignored file.

---

## K. CORS

`ASKDOCS_CORS_ALLOWED_ORIGIN` must be the **exact** deployed frontend origin — scheme + host, no
trailing slash, no path:
```
https://<frontend-domain>
```
The backend (`CorsConfig`) only ever allows exactly one configured origin — it never falls back to a
wildcard (`*`), in production or otherwise. If the frontend is later redeployed to a different domain
(e.g., a new Vercel project or a custom domain), this variable must be updated to match, or every
request from the browser will be blocked by CORS (see §O.5).

---

## L. Vercel/Netlify frontend deployment

- Root directory: `frontend`
- Build command: `npm install && npm run build`
- Output directory: `dist`
- Environment variable: `VITE_API_BASE_URL=https://<backend-domain>`, set as a **build-time**
  variable in the platform's project settings (not a runtime/server variable — this app has no
  server component on the frontend side at all, it's a static build).
- **Changing `VITE_API_BASE_URL` after the fact requires a new build/deployment**, not just a
  restart — the value is compiled into the JavaScript bundle, it isn't read at request time (§D).

---

## M. Production verification

**Safe, free, read-only checks first:**
```bash
curl https://<backend-domain>/api/health
# expect: {"status":"UP"}

curl https://<backend-domain>/api/documents
# expect: 200 with a JSON array (empty array is fine and still proves PostgreSQL is reachable -
# a DB problem would surface as a 500 here, not a clean empty list)
```

**Then the complete functional test** (⚠️ **this invokes OpenAI and will incur real API cost** —
uploading calls the Embeddings API, asking a question calls the Responses API):

1. Upload a small real test document.
   ```bash
   curl -X POST https://<backend-domain>/api/documents -F "file=@/path/to/test.pdf"
   ```
   Expect `HTTP 201` and `"status":"READY"` in the body (ingestion is synchronous, so `READY`/`FAILED`
   is already final by the time this returns).
2. List documents and confirm it appears with `"status":"READY"`.
   ```bash
   curl https://<backend-domain>/api/documents
   ```
3. Ask a question about it.
   ```bash
   curl -X POST https://<backend-domain>/api/documents/<documentId>/chat \
     -H "Content-Type: application/json" \
     -d '{"question": "What is this document about?"}'
   ```
4. Confirm the response contains a real, grounded `answer` and a non-empty `citations` array — this
   is the strongest end-to-end signal that pgvector retrieval **and** the OpenAI Responses API are
   both working correctly in production.

Destructive `DELETE` testing against production data isn't necessary for a basic health check — only
delete the specific test document you uploaded for this verification, and only once you're satisfied.

---

## N. API endpoints

All backend contracts, taken directly from `DocumentController` and its DTOs — nothing here is
aspirational.

### `POST /api/documents`
`multipart/form-data`, field name `file`. Response `201`:
```json
{ "documentId": "3fa4c1d2-...", "status": "READY" }
```

### `GET /api/documents`
Response `200`:
```json
[
  {
    "id": "3fa4c1d2-...",
    "originalFilename": "report.pdf",
    "contentType": "application/pdf",
    "fileSize": 204800,
    "pageCount": 4,
    "status": "READY",
    "uploadedAt": "2026-01-01T00:00:00Z",
    "updatedAt": "2026-01-01T00:00:00Z"
  }
]
```

### `POST /api/documents/{documentId}/chat`
Request:
```json
{ "question": "What is the refund policy?" }
```
Response `200`:
```json
{
  "answer": "Refunds are available within 30 days of purchase.",
  "citations": [
    { "page": 2, "chunk": 5 },
    { "page": 3, "chunk": 1 }
  ]
}
```
`page` is `null` for non-paginated formats (TXT/DOCX/Markdown). If the document doesn't contain
enough information to answer, `answer` is a fixed deterministic sentence and `citations` is `[]` —
never fabricated.

### `DELETE /api/documents/{documentId}`
`204 No Content` on success (also on a document whose stored file is already missing). `404` if the
document doesn't exist.

### `GET /api/health`
```json
{ "status": "UP" }
```
This is a **liveness check only** — it does not verify database or OpenAI connectivity (§P).

Every error response, regardless of endpoint, has this shape:
```json
{ "timestamp": "...", "status": 500, "error": "Internal Server Error", "message": "...", "path": "/api/..." }
```
`message` is always a safe, human-readable string — never a raw exception message or stack trace.

---

## O. Troubleshooting (real problems encountered deploying this project)

**1. Railway couldn't detect the Java app — it was building from the repository root.**
Symptom: `Script start.sh not found` / `Railpack could not determine how to build the app.`
Cause: this is a monorepo; Railway had no `pom.xml` to find at the repo root.
Fix: set the Railway service's root directory to `backend`. See §G for the full explanation.

**2. The backend tried to connect to `jdbc:postgresql://localhost:5432/askdocs` in production.**
Cause: `ASKDOCS_DB_URL` wasn't actually set on the Railway service, so the property fell back to its
local-development default (`localhost`) — which obviously doesn't exist inside a Railway container.
Fix: set `ASKDOCS_DB_URL` (and `ASKDOCS_DB_USERNAME`/`ASKDOCS_DB_PASSWORD`) explicitly on the backend
service, pointing at the Railway Postgres service's actual internal connection details (§H, §I).

**3. pgvector was initially missing.**
Symptom: the app failed to boot (or failed on first embedding write) against a fresh database.
Verification:
```sql
SELECT extname, extversion FROM pg_extension WHERE extname = 'vector';
```
Fix:
```sql
CREATE EXTENSION IF NOT EXISTS vector;
```
Run once against the production database before the backend's first real boot. See §F for why
Hibernate's `ddl-auto=update` cannot do this step itself.

**4. Railway's web UI appeared not to reliably reflect updated environment variable values.**
An edited variable didn't seem to take effect through the dashboard alone in at least one case. The
Railway CLI (`railway variable list` / `railway variable set`, §J) was used to directly inspect and
correct the values the service actually had, which resolved the ambiguity.

**5. The frontend reported "Unable to reach the backend."**
This message is deliberately generic (it covers both `NetworkError` and CORS-blocked requests — the
browser doesn't expose the specific reason for a blocked `fetch` to JavaScript). When you see it in
production, check, in order:
- `VITE_API_BASE_URL` was actually set at **build time** for the deployed frontend build (§D, §L) —
  not left defaulting to `localhost`.
- `ASKDOCS_CORS_ALLOWED_ORIGIN` on the backend exactly matches the frontend's real deployed origin
  (§K).
- The frontend was actually **rebuilt** after any env var change — restarting alone does nothing for
  a Vite build-time variable.
- The backend's own health endpoint (`GET /api/health`) responds at all — if the backend itself is
  down, everything above is moot.

**6. Inspecting Railway deployment logs.**
Railway's dashboard has a Deployments/Logs view per service showing build output and runtime stdout —
this is where Spring Boot's own startup log (including any database-connection failure or
`Application failed to start` message) actually appears. Check here first for anything that looks
like a boot failure rather than a runtime request failure.

**7. Use Railway's private database hostname from the Railway backend service — not `localhost`.**
The Railway Postgres service's connection details are only meaningfully reachable via its private
internal hostname from *another Railway service in the same project* — not from your local machine,
and never `localhost` from within the deployed backend. If you need to connect to the production
database from your own machine for a one-off check, use Railway's provided public/proxy connection
option (if enabled) or the CLI, not the internal hostname.

---

## P. Known limitations (verified against the current codebase, not assumed)

- **Original uploaded file bytes are stored on local filesystem** (`LocalFileSystemDocumentStorage`,
  `ASKDOCS_STORAGE_BASE_PATH`). Verified: no code path anywhere reads them back after ingestion — the
  RAG pipeline serves entirely from PostgreSQL (extracted chunks + embeddings). On Railway without an
  attached persistent volume, these files do not survive a redeploy; this has no effect on any
  current feature.
- **RAG data (chunks + embeddings) is durably persisted in PostgreSQL**, confirmed via
  `DocumentChunk`'s `text` (`columnDefinition = "text"`, not a length-limited `varchar`) and
  `embedding` (`vector(1536)`) column mappings.
- **`GET /api/health` checks process liveness only** — confirmed by reading `HealthController`: it
  unconditionally returns `{"status":"UP"}` with no database or OpenAI check.
- **Schema management uses `ddl-auto=update`**, not a migration tool. Fine for an empty first
  deployment; a future schema change against a database with real rows should be reviewed manually
  rather than trusted to Hibernate.
- **Logging is minimal.** Confirmed: the only application-level log statement in the entire backend
  is the centralized catch-all in `GlobalExceptionHandler`, which logs the exception and request URI
  only — never document text, request bodies, or API keys.
- **No authentication exists on any endpoint.** Confirmed across `DocumentController` and
  `HealthController` — this is an explicit, deliberate V1 scope decision, not an oversight.
- **No pgvector index** (ivfflat/hnsw) exists on the `embedding` column — only a plain B-tree index on
  `document_id`. Irrelevant at V1 data volumes; would matter if chunk counts grew very large.
- **No frontend automated test framework** — verification is TypeScript compilation, production
  build, and manual browser testing only.
