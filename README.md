# AskDocs AI

## 1. Overview

AskDocs AI is a document question-answering application. You upload a document, the backend
extracts and indexes its content, and you can then ask natural-language questions about it and get
answers grounded in the document's actual text, with citations pointing back to where the answer
came from.

It's a Retrieval-Augmented Generation (RAG) application: a Spring Boot backend handles ingestion and
retrieval, PostgreSQL with the pgvector extension stores and searches embeddings, and OpenAI provides
both the embeddings and the answer generation. The frontend is a React/TypeScript single-page app.

## 2. What AskDocs AI does

1. You upload a PDF, DOCX, TXT, or Markdown file.
2. The backend extracts its text, splits it into chunks, and generates an embedding for each chunk
   via the OpenAI Embeddings API, storing everything in PostgreSQL/pgvector.
3. You ask a question about the document.
4. The backend embeds your question, finds the most semantically relevant chunks via pgvector
   similarity search, and asks the OpenAI Responses API to answer using only that retrieved content.
5. You get back an answer plus a list of the source locations (pages, for paginated formats) it was
   grounded in. If the document doesn't contain enough information to answer, the app says so
   explicitly rather than guessing.

## 3. Main V1 features

- Upload PDF, DOCX, TXT, or Markdown documents (up to 25 MB).
- Automatic text extraction, chunking, and embedding generation on upload.
- Document library: list, select, and delete uploaded documents.
- Per-document chat with grounded, citation-backed answers.
- Structured citations (page number for paginated documents; a plain "document content" label for
  non-paginated formats where a page number doesn't exist) rendered as part of the API response, not
  parsed out of the model's answer text.
- Assistant answers are rendered as Markdown (bold, italic, headings, lists, paragraphs, line
  breaks) rather than displayed as raw Markdown syntax.
- Responsive UI (desktop, tablet, mobile widths) with accessible focus states, keyboard submission,
  and clear loading/error states throughout.
- Centralized backend error handling with no leaked stack traces or internal exception details.

## 4. Architecture overview

```
Browser (React SPA)
  │  REST (JSON / multipart)
  ▼
Spring Boot backend
  │
  ├─ Document ingestion: storage → type detection → text extraction → chunking → embeddings → pgvector
  └─ Question answering: embed question → pgvector similarity search → prompt assembly → OpenAI → answer + citations
  │
  ▼
PostgreSQL + pgvector
  │
  ▼
OpenAI API (Embeddings + Responses)
```

Document ingestion in V1 is **synchronous**: `POST /api/documents` performs storage, extraction,
chunking, and embedding within the same request/response cycle, returning only once the document is
`READY` (or `FAILED`). There is no background job queue.

The full design rationale lives in [`docs/architecture/software-design-document.md`](docs/architecture/software-design-document.md).
The practical guide to running and deploying this project is [`docs/setup-and-deployment.md`](docs/setup-and-deployment.md).

## 5. Technology stack

**Backend**: Java 21, Spring Boot 4 (Web MVC + Data JPA), PostgreSQL with pgvector, Apache Tika +
PDFBox for extraction, the official OpenAI Java SDK, Maven.

**Frontend**: React 19, TypeScript, Vite, Tailwind CSS 4, `react-markdown` (+ `remark-breaks`) for
rendering assistant answers. No routing library (single-view app), no global state library (plain
React state/hooks).

**Infrastructure (production)**: Railway (backend + PostgreSQL/pgvector), Vercel or Netlify
(frontend static build), OpenAI API.

## 6. Repository structure

```
AskDocsAI/
├── backend/
│   ├── src/main/java/com/askdocs/
│   │   ├── ai/            RAG pipeline: embedding, llm, prompt, retrieval, RagAnswerService
│   │   ├── config/        CORS and OpenAI client configuration
│   │   ├── document/      controller, service, repository, entity, dto, storage, extraction, chunking
│   │   ├── exception/     centralized exception types + GlobalExceptionHandler
│   │   └── health/        GET /api/health
│   ├── src/test/          unit + real-Postgres integration tests
│   └── pom.xml
├── frontend/
│   └── src/
│       ├── components/    layout/, documents/, chat/, workspace/ (presentational)
│       ├── hooks/         useDocuments, useDocumentProcessing, useChat, useBackendHealth
│       ├── services/      httpClient.ts (the only fetch call site) + one service per resource
│       ├── types/         TypeScript types mirroring the backend DTOs
│       └── utils/
├── docker-compose.yml      local PostgreSQL + pgvector for development
├── docker/postgres/        pgvector extension init script
└── docs/
    ├── architecture/software-design-document.md
    └── setup-and-deployment.md
```

## 7. Supported document types and upload limits

- Formats: PDF, DOCX, TXT, Markdown (`.md`). Detected server-side via Apache Tika content-sniffing,
  not trusted from the client-supplied `Content-Type` header.
- Maximum file size: **25 MB** (`spring.servlet.multipart.max-file-size`).
- Maximum total request size: **30 MB** (`spring.servlet.multipart.max-request-size`).
- The frontend performs the same 25 MB / format check client-side for fast feedback
  (`frontend/src/utils/fileValidation.ts`), but the backend is the authoritative validator — an
  oversized upload still gets a clean `413` from the server regardless of the client check.

## 8. RAG pipeline explanation

**Ingestion** (`POST /api/documents`, synchronous):
1. File bytes are stored via a `DocumentStorage` interface (`LocalFileSystemDocumentStorage` in V1).
2. Document type is detected (Tika).
3. Text is extracted (`PdfBoxTextExtractor` for PDFs, page-aware; Tika for DOCX/TXT/Markdown).
4. Content is deterministically chunked in Java (paragraph → sentence → hard-cut boundary
   preference, ~1000-1200 characters per chunk, 100-character overlap). PDF chunks never cross page
   boundaries. No LLM is involved in chunking.
5. Each chunk is embedded via the OpenAI Embeddings API (`text-embedding-3-small`, 1536 dimensions)
   in a single batched call and persisted to PostgreSQL with its vector.
6. The document's status becomes `READY`, or `FAILED` if any step above throws.

**Question answering** (`POST /api/documents/{id}/chat`):
1. The question is embedded via the same OpenAI Embeddings API.
2. The top-K (default 5) most similar chunks for that document are retrieved via a pgvector
   cosine-distance query (`embedding <=> ...`).
3. If no chunks exist for the document, or the retrieved chunks don't actually contain enough
   information, the model is instructed to respond with a fixed, deterministic sentence rather than
   guess — and in that case the API returns an **empty citations list**, not citations to irrelevant
   chunks.
4. Otherwise, the retrieved chunk text is assembled into a prompt (each chunk labeled `[Source N]`
   for the model's internal grounding use) and sent to the OpenAI Responses API.
5. The response returns the generated answer text plus structured citations
   (`{"page": <int|null>, "chunk": <int|null>}` per retrieved chunk). The `[Source N]` labels are an
   internal prompting detail — the frontend strips them from the displayed answer, and citations are
   always taken from the structured `citations` array, never parsed out of the answer text.

## 9. Local development setup

You need: Java 21, Maven (see §11), Node.js/npm, Docker (for local PostgreSQL+pgvector, or a native
Postgres install with pgvector), and an OpenAI API key if you want to exercise real uploads/chat.

```bash
git clone https://github.com/pranjal-mordor/askdocs-ai.git
cd askdocs-ai
cp .env.example .env
cp frontend/.env.example frontend/.env
```

Fill in real values in `.env` (`POSTGRES_PASSWORD`, `OPENAI_API_KEY`) — never commit this file (it's
gitignored). See §10 for what each variable does, and
[`docs/setup-and-deployment.md`](docs/setup-and-deployment.md) for the full step-by-step walkthrough.

## 10. Environment variables

| Variable | Where | Default (local) | Purpose |
|---|---|---|---|
| `ASKDOCS_DB_URL` | backend | `jdbc:postgresql://localhost:5432/askdocs` | JDBC connection string |
| `ASKDOCS_DB_USERNAME` | backend | `askdocs` | Database user |
| `ASKDOCS_DB_PASSWORD` | backend | *(none — required)* | Database password |
| `ASKDOCS_JPA_DDL_AUTO` | backend | `update` | Hibernate schema management mode |
| `ASKDOCS_CORS_ALLOWED_ORIGIN` | backend | `http://localhost:5173` | Single allowed frontend origin |
| `OPENAI_API_KEY` | backend | *(empty)* | OpenAI API key |
| `ASKDOCS_EMBEDDING_MODEL` | backend | `text-embedding-3-small` | OpenAI embedding model |
| `ASKDOCS_LLM_MODEL` | backend | `gpt-4o-mini` | OpenAI model for answer generation |
| `ASKDOCS_RETRIEVAL_TOP_K` | backend | `5` | Number of chunks retrieved per question |
| `ASKDOCS_STORAGE_BASE_PATH` | backend | `./data/documents` | Where uploaded file bytes are written |
| `PORT` | backend | `8080` | HTTP port (`server.port=${PORT:8080}`) |
| `VITE_API_BASE_URL` | frontend, **build-time** | `http://localhost:8080` | Backend origin the frontend calls |

`VITE_API_BASE_URL` is inlined into the JavaScript bundle when `npm run build` runs — it is **not**
read at runtime. Changing it requires a rebuild, not just a restart. See §13 and
`docs/setup-and-deployment.md` for the production implications.

## 11. Running the backend locally

This repository has no Maven wrapper — Maven is expected to already be available (e.g. via your IDE
or a system install). From `backend/`, with PostgreSQL running (§13) and the env vars above exported:

```bash
cd backend
mvn spring-boot:run
```

The API is served at `http://localhost:8080` (or whatever `PORT` is set to).

## 12. Running the frontend locally

```bash
cd frontend
npm install
npm run dev
```

Served at `http://localhost:5173` by default. Requires `frontend/.env` with `VITE_API_BASE_URL`
pointing at the running backend.

## 13. Running PostgreSQL + pgvector locally

```bash
docker compose up -d
```

This starts `pgvector/pgvector:pg17` (a Postgres image with the pgvector extension available) and
runs `docker/postgres/init-pgvector.sql` (`CREATE EXTENSION IF NOT EXISTS vector;`) automatically on
first container start. Hibernate then creates the `documents`/`document_chunks` tables on backend
boot (`ASKDOCS_JPA_DDL_AUTO=update`) — but note that Hibernate creates *tables*, not the *extension*;
the extension has to already exist, which is exactly what the init script is for.

## 14. Running tests

Backend (from `backend/`, with PostgreSQL running — several tests are real-Postgres integration
tests, not mocked):
```bash
mvn clean verify
```

Frontend:
```bash
cd frontend
npx tsc -b
npm run build
```

There is no frontend test framework in this project (deliberately deferred — see Known Limitations).

## 15. Production deployment overview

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

Backend deploys to Railway with the service root directory set to `backend` (Railway's Nixpacks
builder auto-detects the Maven project — no Dockerfile needed). Frontend deploys to Vercel/Netlify
with root directory `frontend`, build command `npm run build`, output directory `dist`.
`ASKDOCS_CORS_ALLOWED_ORIGIN` on the backend must exactly match the deployed frontend origin, and
`VITE_API_BASE_URL` must be set as a **build-time** variable on the frontend host.

**The full runbook — every environment variable, the actual Railway pitfalls encountered during this
project's own deployment, verification steps, and troubleshooting — lives in
[`docs/setup-and-deployment.md`](docs/setup-and-deployment.md).**

## 16. API endpoints

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/documents` | Upload a document (`multipart/form-data`, field `file`) |
| `GET` | `/api/documents` | List all documents |
| `GET` | `/api/documents/{id}` | Get one document's metadata |
| `DELETE` | `/api/documents/{id}` | Delete a document, its chunks/embeddings, and its stored file |
| `POST` | `/api/documents/{id}/chat` | Ask a question (`{"question": "..."}`) → `{"answer": "...", "citations": [...]}` |
| `GET` | `/api/health` | Liveness check → `{"status": "UP"}` |

Full request/response examples are in `docs/setup-and-deployment.md` §M/§N. Every error response
follows the same shape: `{"timestamp", "status", "error", "message", "path"}`, with no stack traces
or internal details ever included.

## 17. Known limitations

- **No authentication.** Every endpoint is open. This is a deliberate V1 scope decision, not an
  oversight — adding auth was explicitly out of scope for this phase.
- **`GET /api/health` checks process liveness only** — it does not verify database or OpenAI
  connectivity. A database outage after a successful boot would not be reflected there.
- **Uploaded file storage is local filesystem, not object storage**, and is not read back by any
  current feature after ingestion (the RAG pipeline serves entirely from PostgreSQL). On a hosted
  platform without a persistent volume, the original file bytes do not survive a redeploy — this has
  no effect on any current feature, only on a hypothetical future one (preview/download/reprocessing).
- **`ddl-auto=update`** is used for schema management rather than a migration tool (Flyway/Liquibase).
  Fine for the first deployment against an empty database; a future schema change against a database
  with real data should be reviewed manually.
- **Minimal application-level logging.** Errors are logged centrally with no document content, API
  keys, or request bodies included, but there's little per-stage diagnostic logging beyond that.
- **No frontend automated test suite** — verification is TypeScript compilation, production build,
  and manual browser testing.
- **Synchronous, single-request ingestion** with no background job queue — a very large document
  could take long enough that a hosting platform's request timeout becomes a real (untested) risk.

## License
Placeholder section for license details.
