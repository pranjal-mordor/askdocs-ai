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
- **Key Components**:
  - `Header`: Standard navigation and branding.
  - `UploadPanel`: Handles file drag-and-drop, selection, and upload triggering.
  - `DocumentPreview`: Displays structural metadata of the uploaded document.
  - `ChatPanel`: Orchestrates the dialogue feed and state.
  - `ChatMessage`: Renders individual messages (user questions and AI answers).
  - `CitationCard`: Renders source citations including page number and chunk information.
  - `ChatInput`: User prompt input field.
- **State Management**: Zero complex state managers (No Redux, Context API, or Zustand) will be used in Version 1 to maintain simplicity.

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
  → Text Extraction 
  → Chunking 
  → Embedding Generation (OpenAI Embeddings API) 
  → pgvector Storage (PostgreSQL)
```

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

### Document Chunks

Fields:

- id (UUID, Primary Key)
- document_id (Foreign Key)
- page_number
- chunk_index
- text
- token_count
- embedding
- created_at

Relationship:

One Document has many Document Chunks.

Indexes:

- Primary Key on both tables
- Index on document_id
- Vector index on embedding using pgvector

## 12. REST API Overview

Version 1 exposes the following REST endpoints.

### Documents

#### POST /api/documents
- Upload a document.
- Returns the document identifier and processing status.

#### GET /api/documents
- Returns uploaded documents.

#### GET /api/documents/{id}
- Returns document metadata.

#### DELETE /api/documents/{id}
- Deletes a document together with all associated chunks and embeddings.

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
- **400 Bad Request**
- **404 Not Found**
- **413 Payload Too Large**
- **415 Unsupported Media Type**
- **500 Internal Server Error**

## 13. Error Handling Strategy
*TODO: Document the unified error handling strategy across the frontend, backend, and AI pipeline.*

## 14. Deployment Architecture
*TODO: Document the deployment environments, infrastructure as code, containerization, and hosting solutions.*

## 15. Security Considerations
*TODO: Define security protocols including authentication, authorization, data encryption (at rest and in transit), and secret management.*

## 16. Future Enhancements
*TODO: List prospective features and optimizations planned for subsequent phases.*

## 17. Development Workflow
*TODO: Document the local setup, branch naming conventions, pull request procedures, and CI/CD pipelines.*

## 18. Appendix
*TODO: Include any glossary of terms, external references, or design artifacts.*
