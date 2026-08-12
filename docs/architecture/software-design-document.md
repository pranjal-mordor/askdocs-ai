# AskDocs AI - Software Design Document

## 1. Vision

AskDocs AI is a production-grade document intelligence platform that enables users to upload business documents, ask natural-language questions, and receive accurate, citation-backed answers using Retrieval-Augmented Generation (RAG).

The primary objective is to demonstrate enterprise-grade AI engineering practices while solving a real business problem. The project is designed as a flagship portfolio application to showcase practical RAG architecture, modern backend engineering, clean frontend design, and production deployment.

The application should feel like software that a business would confidently purchase rather than a simple AI demo.

## 2. Project Goals

The goals of AskDocs AI are:

- Build a production-quality RAG application.
- Demonstrate enterprise software architecture.
- Support PDF, DOCX, TXT and Markdown documents.
- Generate accurate answers with source citations.
- Deploy the backend on Railway.
- Deploy the frontend on Vercel.
- Maintain clean, testable and modular code.
- Reuse the successful development workflow established during AskData AI.
- Create a portfolio project that helps secure AI consulting and freelance opportunities.

## 3. Scope

Version 1 includes:

- Upload a single document.
- Extract document text.
- Chunk extracted content.
- Generate embeddings.
- Store embeddings using PostgreSQL with pgvector.
- Retrieve relevant chunks using semantic search.
- Generate answers using the OpenAI Responses API.
- Display citations with page number and chunk information.
- Support PDF, DOCX, TXT and Markdown files.
- Production deployment.
- Responsive web interface.

## 4. Out of Scope

The following features are intentionally excluded from Version 1:

- OCR
- Image understanding
- Table extraction
- Excel support
- PowerPoint support
- Authentication
- Authorization
- User accounts
- Multi-document chat
- Collections
- Folder management
- Sharing
- Permissions
- LangChain
- LlamaIndex
- Hybrid retrieval
- Reranking
- Agents
- Workflow automation
- Multi-tenant support

## 5. Functional Requirements
*TODO: Document the functional requirements, describing specific system behaviors, user actions, and core workflows.*

## 6. Non-Functional Requirements
*TODO: Define the system's operational standards, including performance, reliability, scalability, usability, and availability.*

## 7. High-Level Architecture

The system is composed of a decoupled frontend and backend that communicate over REST APIs, orchestrating a Retrieval-Augmented Generation (RAG) pipeline for document intelligence:

- **React Frontend**: Communicates with the Spring Boot REST API to handle user interactions, document uploads, and chat.
- **Spring Boot Backend**: Orchestrates the entire lifecycle of document ingestion and question answering.
- **Data Flow**: Documents flow through extraction, chunking, embeddings generation, vector storage, retrieval, prompt building, and LLM response generation.
- **PostgreSQL Database with pgvector**: Stores document metadata and chunk embeddings.
- **OpenAI Embeddings API**: Generates vector representations of document chunks and incoming questions.
- **OpenAI Responses API**: Generates natural language answers based on retrieved document chunks.

## 8. Backend Architecture

The backend application follows a clean, layered, and modular design adhering to enterprise software engineering standards:

- **Thin Controllers**: Controllers are responsible solely for handling HTTP requests, input validation, and mapping responses, delegating all business logic to services.
- **Business Logic in Services**: Centralized services manage core business processes, document workflows, and RAG pipelines.
- **Repository Layer for Persistence**: Encapsulates data access and persistence logic using the Spring Repository pattern.
- **AI Component Isolation**: Interaction with OpenAI or embedding services is hidden behind clean interfaces to ensure high testability and flexibility.
- **Document Storage Isolation**: Uploaded document bytes are accessed only through a `DocumentStorage` interface; business logic never depends on filesystem APIs directly. The initial local-development implementation is `LocalFileSystemDocumentStorage`. The storage implementation must be replaceable later (e.g. object storage) without changing document-processing business logic.
- **Chunking Isolation**: `ChunkingService` operates on the extracted representation (`ExtractedDocument`) rather than the original file type or raw bytes. Its conceptual API is `ChunkingService.chunk(UUID documentId, ExtractedDocument extractedDocument)`. It is responsible only for splitting extracted content, assigning `page_number`, assigning `chunk_index`, and calculating an estimated `token_count`. It must not persist chunks, generate embeddings, call OpenAI, perform retrieval, modify `Document` status, or access filesystem storage.
- **Design Principles**:
  - **Single Responsibility Principle (SRP)**: Each class is dedicated to a single, focused concern.
  - **Constructor Injection**: All dependencies are injected via constructors to ensure immutability and ease unit testing.
  - **Composition Over Inheritance**: Promotes flexible, decoupled components by delegating responsibilities rather than using rigid inheritance hierarchies.
  - **Data Transfer Objects (DTOs)**: DTOs are used for all API communication. Backend entities are never exposed directly to ensure encapsulation of internal data models.

### Package Structure
```text
com.askdocs
├── config
├── common
├── exception
├── document
│   ├── controller
│   ├── service
│   ├── repository
│   ├── entity
│   ├── dto
│   ├── storage
│   ├── extraction
│   └── chunking
├── ai
│   ├── embedding
│   ├── llm
│   ├── prompt
│   └── retrieval
└── health
    └── controller
```

## 9. Frontend Architecture

The React user interface prioritizes simple state management and clear component delegation:

- **State Ownership**: `App.tsx` owns the application state (uploaded document metadata, chat history, and current app status).
- **Presentational Components**: Components are modular, receive data and callbacks via props, and focus on rendering their respective UI states.
- **Key Components** (actual, as implemented under `components/`):
  - `AppHeader` / `AppShell` (`layout/`): branding, backend status indicator, and the overall sidebar/workspace layout.
  - `DocumentSidebar`, `DocumentList`, `DocumentListItem`, `UploadButton` (`documents/`): the document library and upload action.
  - `ChatWorkspace`, `ChatMessage`, `QuestionComposer`, `CitationList`, `ChatEmptyState` (`chat/`): the per-document Q&A workspace. `ChatMessage` renders the assistant's answer as Markdown (via `react-markdown` + `remark-breaks`, no raw-HTML pass-through) while the user's own question is always rendered as plain text.
  - `EmptyWorkspace` (`workspace/`): the "no document selected" state.
  - There is no `DocumentPreview` component — document preview is out of scope for V1 (§4).
- **State Management**: `App.tsx` owns shared state (documents, selected document); chat state is owned by the `useChat` hook, scoped to the currently selected document. Zero complex state managers (no Redux, Context API, or Zustand) are used, as planned.

### File Structure
```text
src/
├── components
├── services
├── hooks
├── types
├── utils
├── assets
└── App.tsx
```

## 10. AI Architecture (RAG Pipeline)

The AI capability is structured as a clear two-phase pipeline:

### Document Ingestion Flow
```
Document Upload 
  → Storage (DocumentStorage) 
  → Document Type Detection 
  → Text Extraction 
  → Metadata Update (status: READY or FAILED) 
  → Chunking 
  → Embedding Generation (OpenAI Embeddings API) 
  → pgvector Storage (PostgreSQL)
```

Version 1 document ingestion is synchronous. The `POST /api/documents` request performs storage, type detection, text extraction, and metadata update within the same request/response cycle; the response is returned only after this processing completes, with `status` reflecting `READY` or `FAILED`. Version 1 does not introduce queues, background workers, polling, Kafka, or workflow engines for document processing.

Raw extracted text is transient application data: it is held in memory during processing and passed forward to the chunking pipeline. It is not persisted on the `Document` entity. `DocumentChunk` does persist chunk-level text (`text`, mapped as a PostgreSQL `text` column, not a length-limited `varchar`).

### Document Chunking (V1 Design)

Chunking is deterministic, character-based splitting performed entirely in Java. It never calls an LLM.

**Size and overlap** (V1 configuration constants, not LLM-generated values):
- Target chunk size: 1000 characters.
- Maximum chunk size: 1200 characters.
- Overlap: 100 characters between consecutive chunks.

**Boundary preference**, in order: paragraph boundaries, then sentence boundaries, then a hard character cut as a final fallback. The algorithm remains deterministic throughout.

**PDF page boundaries are hard chunk boundaries.** A chunk never spans multiple PDF pages. Each PDF chunk receives exactly one 1-based `page_number` corresponding to its source page, preserving unambiguous future citations.

**Non-PDF formats** (TXT, Markdown, DOCX) always have `page_number = null`. Page numbers are never manufactured for non-paginated formats.

**`chunk_index`** is 0-based, monotonically increasing, and global across the entire document — it is not reset per page or per section.

**Small trailing fragments**: a very small trailing fragment is merged with the preceding chunk when doing so does not exceed the 1200-character maximum. Chunks are never merged across a PDF page boundary. Empty chunks are never created.

**Empty content**: documents or pages containing only whitespace produce zero chunks.

**Markdown**: headings matching `#` through `######` act as preferred section boundaries when the extracted Markdown syntax is preserved. Large Markdown sections remain subject to the normal 1000/1200 character limits. V1 does not introduce a Markdown parser dependency, and heading text is not persisted as chunk metadata, since the `DocumentChunk` schema has no heading field.

**`token_count`** is an estimated value calculated deterministically in Java as `ceil(text.length / 4.0)`. This is an approximation, not an exact model tokenizer count.

**Conceptual API**:
```
ChunkingService.chunk(UUID documentId, ExtractedDocument extractedDocument) -> List<DocumentChunk>
```
`ChunkingService` operates on `ExtractedDocument` rather than the original file type. `ExtractedDocument` already represents flat extracted text (TXT/Markdown/DOCX) or page-aware extracted text (PDF), so `ChunkingService` does not depend on `SupportedDocumentType` unless a concrete requirement emerges that `ExtractedDocument` cannot satisfy.

**Integration status**: `ChunkingService` is fully wired into the `POST /api/documents` ingestion flow (`DocumentServiceImpl.uploadDocument`) — chunking, embedding generation, and pgvector persistence all happen synchronously within the upload request, as described above.

**Required tests**:
- Target-size splitting.
- Maximum-size enforcement.
- Overlap correctness.
- Paragraph boundary preference.
- Sentence boundary preference.
- Hard-cut fallback.
- Small input produces one chunk.
- Empty input produces zero chunks.
- PDF chunks never cross pages.
- Correct 1-based PDF `page_number`.
- Global 0-based `chunk_index`.
- TXT/DOCX/Markdown `page_number` is null.
- Markdown heading boundaries.
- Small trailing fragment merging.
- Estimated `token_count` calculation.
- Real extraction → chunking tests using the existing PDF/DOCX/TXT/Markdown fixtures.

### Question Answering Flow
```
Question 
  → Question Embedding (OpenAI Embeddings API) 
  → Similarity Search (Cosine/L2 distance in pgvector) 
  → Top-K Chunks Retrieval 
  → Prompt Builder (Context + Question assembly) 
  → OpenAI Responses API 
  → Answer with Citations (Page numbers & chunks)
```

## 11. Database Design

### Database Overview

AskDocs AI uses PostgreSQL as its primary relational database with the pgvector extension for semantic vector search.

The database stores two core entities:

- Documents
- Document Chunks

The schema is intentionally minimal for Version 1 while remaining extensible for future enhancements.

### Documents

Fields:

- id (UUID, Primary Key)
- filename
- original_filename
- storage_key
- content_type
- file_size
- page_count
- status
- uploaded_at
- updated_at

Status values:

- UPLOADING
- PROCESSING
- READY
- FAILED

Field Semantics:

- `original_filename`: the filename supplied by the user at upload time.
- `storage_key`: the internal reference used by `DocumentStorage` to locate the persisted file bytes; it is not user-facing.
- `filename` is retained unchanged for now and must not be repurposed as the storage key.
- `page_count`: populated from PDF processing, where page boundaries are meaningful. TXT and Markdown are non-paginated formats and have `page_count = null`. DOCX `page_count` remains `null` for Version 1, since accurate pagination requires layout/rendering behavior that is outside the current scope.

### Document Chunks

`DocumentChunk` is a persistence entity, not merely a transient record.

Fields:

- id (UUID, Primary Key)
- document_id (Foreign Key)
- page_number (nullable Integer)
- chunk_index (Integer)
- text
- token_count (Integer)
- embedding (vector(1536), not null - matches the `text-embedding-3-small` embedding dimension)
- created_at

Field Semantics:

- `page_number`: for PDF, the 1-based page number of the chunk's source page; a chunk never spans multiple PDF pages. For TXT, Markdown, and DOCX, always `null` — page numbers are never manufactured for non-paginated formats.
- `chunk_index`: 0-based, monotonically increasing, and global across the entire document; not reset per page or per section.
- `token_count`: an estimated token count calculated deterministically in Java as `ceil(text.length / 4.0)`; an approximation, not an exact model tokenizer count.
- `embedding`: a 1536-dimension `vector` column (matching `text-embedding-3-small`), not null - chunks are only persisted once their embedding has been generated (`ChunkEmbeddingServiceImpl.embedAndPersist`).

Relationship:

One Document has many Document Chunks.

Indexes:

- Primary Key on both tables
- Index on document_id
- No dedicated vector index (ivfflat/hnsw) exists on `embedding` in V1 - similarity search is a plain sequential scan ordered by distance. Acceptable at V1 data volumes; would be worth revisiting if chunk counts grow substantially.

## 12. REST API Overview

Version 1 exposes the following REST endpoints.

### Documents

#### POST /api/documents
- Upload a document.
- Returns the document identifier and processing status.

#### GET /api/documents
- Returns uploaded documents.
- Returns `200 OK` with a JSON array (an empty array if no documents exist).

##### Response Body
```json
[
  {
    "id": "uuid",
    "originalFilename": "report.pdf",
    "contentType": "application/pdf",
    "fileSize": 2048,
    "pageCount": 4,
    "status": "READY",
    "uploadedAt": "2026-01-01T00:00:00Z",
    "updatedAt": "2026-01-01T00:00:00Z"
  }
]
```

#### GET /api/documents/{id}
- Returns document metadata.
- Returns `200 OK` with a single document object (same shape as one element of the `GET /api/documents` array above), or `404 Not Found` if the document does not exist.

#### DELETE /api/documents/{id}
- Deletes a document together with all associated chunks, embeddings, and its stored file bytes.
- Returns `204 No Content` on success, or `404 Not Found` if the document does not exist.
- Deleting a document whose stored file is already missing still succeeds; the desired end state ("no document, no stored file") is already satisfied.

### Document Chat

#### POST /api/documents/{id}/chat
- Accepts a natural language question.
- Performs semantic retrieval.
- Generates an answer using the OpenAI Responses API.
- Returns the answer together with citations.

##### Request Body
```json
{
  "question": "..."
}
```

##### Response Body
```json
{
  "answer": "...",
  "citations": [
    {
      "page": 1,
      "chunk": 3
    }
  ]
}
```

### Health

#### GET /api/health
- Returns application health information.
- Returns `200 OK`.

##### Response Body
```json
{
  "status": "UP"
}
```

### Standard Error Response

Every endpoint returns a consistent error response containing:

- timestamp
- status
- error
- message
- path

### HTTP Status Codes

- **200 OK**
- **201 Created**
- **204 No Content**
- **400 Bad Request** — malformed uploads, such as a missing file, blank filename, or empty file.
- **404 Not Found**
- **413 Payload Too Large**
- **415 Unsupported Media Type** — the uploaded document format is not supported.
- **500 Internal Server Error**

## 13. Error Handling Strategy
*TODO: Document the unified error handling strategy across the frontend, backend, and AI pipeline.*

## 14. Deployment Architecture

V1 is deployed as three independent pieces, no containerization or infrastructure-as-code involved:

```
Browser → Vercel/Netlify (frontend, static build) → Railway (Spring Boot backend) → Railway PostgreSQL + pgvector → OpenAI API
```

The backend deploys directly from this monorepo's `backend/` subdirectory via Railway's Nixpacks
Maven auto-detection (no Dockerfile, no Maven wrapper). The frontend deploys as a static Vite build
from `frontend/`. This is deliberately the simplest topology that works for V1 - no queues, no
containers, no CDN configuration beyond what the hosting platforms provide by default.

This section stays intentionally high-level. The full operational detail - exact environment
variables, the real problems hit deploying this project and how they were resolved, and the
production verification steps - lives in
[`docs/setup-and-deployment.md`](../setup-and-deployment.md), which is the source of truth for
*running* the system rather than *designing* it.

## 15. Security Considerations
*TODO: Define security protocols including authentication, authorization, data encryption (at rest and in transit), and secret management.*

## 16. Future Enhancements
*TODO: List prospective features and optimizations planned for subsequent phases.*

## 17. Development Workflow
*TODO: Document the local setup, branch naming conventions, pull request procedures, and CI/CD pipelines.*

## 18. Appendix
*TODO: Include any glossary of terms, external references, or design artifacts.*
