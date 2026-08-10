# AskDocs AI Engineering Constitution

> Every implementation session begins by reading this document.
>
> These rules exist to maintain consistency, architectural integrity, and production-quality code throughout the project.
>
> When implementation convenience conflicts with these rules, the rules take precedence unless an architectural decision explicitly changes them.

---

# Project Goal

Build a production-quality AI application that businesses would confidently pay for.

This project is **not** a demo, tutorial, or "Chat with PDF" clone.

Every architectural and implementation decision should improve:

- Maintainability
- Readability
- Reliability
- Business value
- Portfolio quality

---

# Core Philosophy

- Architecture before implementation.
- Keep Version 1 intentionally small.
- Business value over flashy AI features.
- Prefer readability over cleverness.
- Simplicity over unnecessary abstraction.
- Composition over inheritance.
- Explicit code over clever code.
- Optimize for long-term maintainability.

---

# Technology Standards

Backend

- Java 21
- Spring Boot
- Maven
- PostgreSQL
- pgvector

Frontend

- React
- TypeScript
- Vite
- Tailwind CSS
- shadcn/ui

AI

- OpenAI Responses API
- OpenAI Embeddings API

---

# General Coding Rules

- Follow the Single Responsibility Principle.
- Constructor injection only.
- Never use field injection.
- Keep methods small and focused.
- Keep classes cohesive.
- Avoid duplicated logic.
- Avoid deep nesting.
- Avoid unnecessary abstractions.
- Remove dead code.
- Never leave commented-out code.
- Never commit unfinished experiments.

---

# Naming

Use names that explain intent.

Examples

- Classes use nouns.
- Methods use verbs.
- Booleans read naturally.
- Avoid abbreviations.
- Avoid magic strings.
- Prefer descriptive variable names.

Good

- DocumentService
- ChunkingService
- generateEmbedding()
- isReady()

Bad

- Util
- Manager
- process()
- flag

---

# Backend Rules

Controllers should:

- Handle HTTP only.
- Validate requests.
- Delegate to services.
- Return DTOs.
- Never contain business logic.
- Never call repositories directly.
- Never call OpenAI directly.

Services should:

- Contain business logic.
- Be independently testable.
- Avoid HTTP knowledge.
- Depend on abstractions where appropriate.

Repositories should:

- Handle persistence only.
- Never contain business logic.

Entities should:

- Represent persistence.
- Never be exposed through REST.

DTOs should:

- Represent API contracts.
- Never contain persistence logic.

---

# AI Rules

The AI pipeline is intentionally modular.

EmbeddingClient

- Generates embeddings only.

LlmClient

- Generates responses only.

PromptBuilder

- Builds prompts only.

ChunkingService

- Splits documents only.

RetrievalService

- Performs semantic retrieval only.

Never merge these responsibilities.

Never call OpenAI outside:

- LlmClient
- EmbeddingClient

LLMs orchestrate.

Java computes.

Use Java for:

- Validation
- Parsing
- Business rules
- Calculations
- Transformations

Do not ask the LLM to perform deterministic work.

---

# Frontend Rules

App.tsx owns application state.

Components remain presentational.

Business logic belongs in services.

Prefer props over global state.

Version 1 intentionally avoids:

- Redux
- Context
- Zustand

Do not introduce state libraries unless explicitly approved.

---

# Error Handling

Never swallow exceptions.

Use centralized exception handling.

Return meaningful error messages.

Never expose stack traces.

Log unexpected failures.

Never log:

- API keys
- Secrets
- Tokens
- Sensitive document contents

---

# Configuration

Never hardcode:

- API keys
- Passwords
- URLs
- Model names
- File paths
- Environment-specific values

Use configuration or environment variables.

---

# Dependencies

Every dependency increases maintenance cost.

Before adding one ask:

- Does Java already provide this?
- Does Spring already provide this?
- Is this dependency mature?
- Is it actually necessary?

Avoid unnecessary frameworks.

---

# Documentation

The Software Design Document (SDD) is the architectural source of truth.

Whenever architecture changes:

1. Update the SDD.
2. Review the architecture.
3. Then update implementation.

Implementation must never drift from the architecture.

---

# Development Workflow

Every implementation follows this sequence:

Architecture

↓

Implement one focused task

↓

Compile

↓

Manual test

↓

Review

↓

Commit

One logical change per commit.

Never implement multiple unrelated features together.

---

# Git Rules

Keep commits small.

Use meaningful commit messages.

Commit frequently.

Push regularly.

Never commit:

- Secrets
- API keys
- Generated artifacts
- Temporary files

---

# Collaboration Rules

AI coding assistants are implementation assistants.

They are **not** software architects.

When using Gemini:

- Modify only the requested files.
- Never refactor unrelated code.
- Never change architecture.
- Never rename packages.
- Never add dependencies without approval.
- Never implement future features.
- Never anticipate future requirements.
- Ask for clarification if requirements are ambiguous.

If asked to create one class:

Create one class.

Nothing more.

---

# Things We Never Add Unless Explicitly Requested

- Authentication
- Authorization
- Docker
- Kubernetes
- Microservices
- LangChain
- LlamaIndex
- OCR
- Agents
- Workflow engines
- Additional databases
- Additional frontend state libraries

Version 1 stays intentionally small.

---

# Final Rule

When multiple valid solutions exist:

Choose the simplest solution that satisfies today's requirements.

Do not design for hypothetical future features.

Production-quality software is built through many small, well-reviewed improvements—not through one giant implementation.