# AskDocs AI

## Overview
Placeholder section for project overview.

## Features
Placeholder section for features list.

## Architecture
Placeholder section for architecture overview.

## Getting Started
Placeholder section for setup and installation instructions.

### Prerequisites
Placeholder section for prerequisites.

### Installation
Placeholder section for installation steps.

## Usage
Placeholder section for usage guide.

## Development
Placeholder section for development guidelines.

## Production Deployment

Deployment topology:

```
Browser
  ↓
Vercel/Netlify (frontend, static build)
  ↓
Railway (Spring Boot backend)
  ↓
Railway PostgreSQL + pgvector
  ↓
OpenAI API
```

### Backend (Railway)

- Railway service root directory: `backend`
- Java 21, built with Maven (`spring-boot-maven-plugin`). No Dockerfile or Maven wrapper is required -
  Railway's Nixpacks builder auto-detects a Maven project from `pom.xml`, builds the executable jar,
  and runs it. If auto-detection ever fails in practice, the fallback is a small Dockerfile - not a
  Maven wrapper.
- The backend reads `PORT` automatically (`server.port=${PORT:8080}`) - Railway injects `PORT` at
  runtime and the app binds to it. Local development is unaffected and still defaults to `8080`.
- Required environment variables (see the full table below).
- CORS: `ASKDOCS_CORS_ALLOWED_ORIGIN` must be set to the exact deployed frontend origin (scheme +
  host, no trailing slash), e.g. `https://<frontend-domain>`. The backend never uses a wildcard
  origin. Local development keeps working via the property's own default,
  `http://localhost:5173`, when the env var isn't set.
- `OPENAI_API_KEY` has no local-development requirement (it defaults to empty so the app and its
  Spring context still start without one - only an actual embedding/chat request needs a real key).
  In production, a real key must be set or every upload and chat request will fail at the point it
  tries to call OpenAI.

### Database (Railway PostgreSQL + pgvector)

- Provision Railway's **pgvector-enabled PostgreSQL template/service** (Railway currently offers this
  as a dedicated template) rather than a plain PostgreSQL instance without the extension.
- Before the backend's first boot against a fresh database, the `vector` extension must be enabled:
  `CREATE EXTENSION IF NOT EXISTS vector;`. Using the pgvector template should provide this already;
  verify it explicitly if a different Postgres provisioning path is used. Hibernate creates the
  `documents`/`document_chunks` tables automatically on first boot (`ASKDOCS_JPA_DDL_AUTO=update`),
  but it cannot create the `vector` extension itself - that's a database-level prerequisite, not
  something the application does.
- If Railway's connection requires SSL, append `?sslmode=require` to `ASKDOCS_DB_URL` (the property
  is the raw JDBC URL, so this needs no code change). Local development has no SSL requirement and is
  unaffected either way.
- Use Railway's built-in backup/persistent-storage features for the database - the application does
  not manage its own backups.

### Storage (local filesystem - current V1 behavior)

Uploaded file bytes are currently written to local disk (`ASKDOCS_STORAGE_BASE_PATH`, default
`./data/documents`) and are **not** read back by any existing feature after ingestion - the RAG
pipeline persists extracted chunks and embeddings in PostgreSQL, and all Q&A serves from there, not
from the original file. Practically:

- Railway's container filesystem is ephemeral across redeploys (and possibly restarts) unless a
  persistent Volume is attached. Losing the original files on redeploy has **no effect on existing
  functionality** (upload, list, delete, chat all continue to work from PostgreSQL state alone).
- This becomes a real requirement only if a future feature needs the original bytes again (document
  preview/download, re-ingestion, virus rescanning). At that point, the smallest fix is a Railway
  Volume mounted at `ASKDOCS_STORAGE_BASE_PATH` (no code change); object storage (S3/R2) would only
  be worth the added complexity if the bytes also need to be reachable from outside the container.
  Neither is implemented in this phase.

### Frontend (Vercel/Netlify)

- Root directory: `frontend`
- Build command: `npm install && npm run build`
- Output directory: `dist`
- `VITE_API_BASE_URL` is a **build-time** environment variable - Vite inlines it into the JavaScript
  bundle when `npm run build` runs. It must be set on the hosting platform's build environment, not
  as a runtime variable, and changing it later requires a rebuild, not just a restart. If it's left
  unset at build time, the bundle silently falls back to `http://localhost:8080` (see
  `frontend/src/services/httpClient.ts`), which will not work in production.

### Environment variables

| Variable | Local default | Production |
|---|---|---|
| `PORT` | `8080` | Supplied automatically by Railway |
| `ASKDOCS_DB_URL` | `jdbc:postgresql://localhost:5432/askdocs` | **Required** - Railway Postgres connection string |
| `ASKDOCS_DB_USERNAME` | `askdocs` | Set if it differs from the Railway-provisioned username |
| `ASKDOCS_DB_PASSWORD` | *(from local `.env`, no built-in default)* | **Required** |
| `ASKDOCS_JPA_DDL_AUTO` | `update` | Usually left as `update`; see the historical schema-mapping caution below |
| `ASKDOCS_CORS_ALLOWED_ORIGIN` | `http://localhost:5173` | **Required** - exact deployed frontend origin |
| `OPENAI_API_KEY` | *(empty; unused locally unless you're testing real calls)* | **Required** |
| `ASKDOCS_EMBEDDING_MODEL` | `text-embedding-3-small` | Usually unchanged |
| `ASKDOCS_LLM_MODEL` | `gpt-4o-mini` | Usually unchanged |
| `ASKDOCS_RETRIEVAL_TOP_K` | `5` | Usually unchanged |
| `ASKDOCS_STORAGE_BASE_PATH` | `./data/documents` | Usually unchanged (see Storage above) |
| `VITE_API_BASE_URL` (frontend, build-time) | `http://localhost:8080` | **Required** - deployed backend origin |

`ddl-auto=update` is safe for the very first deployment against an empty database (equivalent to
`create` when nothing exists yet). It is not a migration tool - a future schema change against a
database with real data should be reviewed manually rather than trusted to apply itself silently.

### Known limitations (deliberately unchanged in this phase)

- `GET /api/health` reports process liveness only (`{"status":"UP"}`) - it does not check database or
  OpenAI connectivity. A database outage after a successful boot would not be reflected here.
- Application-level logging is minimal (errors are logged centrally in `GlobalExceptionHandler`
  without document text, request bodies, or API keys - verified). There is no per-stage ingestion
  logging beyond Spring Boot's own framework logs.

## License
Placeholder section for license details.
