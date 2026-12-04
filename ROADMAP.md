# POC Roadmap — Projects, Document Ingestion, RAG Q&A

Status: agreed (2026-11-30). Phases 1-4 implemented. This document captures the scope and
decisions for the POC.
The target architecture is unchanged: React SPA -> Spring Boot backend -> PostgreSQL + pgvector.

## Scope

A user creates a **project**, uploads **documents** (PDF, `.txt`, `.md`) into it, the documents are
ingested (extract, chunk, embed), and the user can ask **questions** answered from the project's
corpus. Single-user, local/POC only.

## Explicitly out of scope

- Authentication / multi-user / tenancy isolation
- Re-ranking, hybrid (keyword + vector) search, query rewriting
- RAG evaluation harness (comes after the POC; see README "Roadmap")
- Document summaries, chat history persistence

## Decisions

| # | Decision | Choice |
|---|----------|--------|
| 1 | LLM / embeddings access | **OpenAI** (one key for chat and embeddings). Any OpenAI-compatible endpoint still works through `LLM_BASE_URL`. |
| 2 | Framework | **Spring AI 2.0.x** (GA, aligned with Spring Boot 4.1) + `spring-ai-bom`. Not 2.1, which targets Boot 4.2. |
| 3 | Vector store | `PgVectorStore` (spring-ai-starter-vector-store-pgvector), `initialize-schema=true`, HNSW, cosine distance |
| 4 | Relational access | Spring Data JDBC-style repositories (plain, minimal magic) |
| 5 | Migrations | **Flyway** for `projects` / `documents`; Spring AI manages the `vector_store` table itself |
| 6 | File storage | Disk volume `uploads/` mounted in the backend container; metadata in PG. Not DB blobs |
| 7 | Ingestion model | **Async**: `202 Accepted` + `status` field on the document (`PENDING` -> `READY` / `FAILED`), frontend polls |
| 8 | Q&A response | **SSE streaming** (`POST /api/projects/{id}/ask`), final `sources` event with document + page + score |
| 9 | Auth | None — single user, run on localhost only. LLM key stays server-side |
| 10 | Embedding dimension | Explicit env var (`EMBEDDING_DIMENSIONS`); changing embedding model implies recreate table + re-ingest |

## Configuration (env vars)

```bash
# Z.ai (GLM) serves chat and embeddings through one OpenAI-compatible API (one key).
LLM_BASE_URL=https://api.z.ai/api/paas/v4
LLM_API_KEY=...
LLM_CHAT_MODEL=glm-4.6
LLM_EMBEDDING_MODEL=embedding-3
EMBEDDING_DIMENSIONS=1024
DB_URL=jdbc:postgresql://localhost:5433/rag
POSTGRES_USER=rag
POSTGRES_PASSWORD=rag
STORAGE_DIR=uploads
```

`application.yaml` exposes only placeholders with local defaults; no secrets in the repo.

## Phases

### Phase 1 — Data foundation
Dependencies (Spring AI starters, PostgreSQL driver, Flyway), env-based `DataSource` config,
Flyway migrations for `projects` / `documents`, Spring AI wired (OpenAI-compatible client +
`PgVectorStore`), Actuator DB health.
Done when: app boots against `localhost:5433`, `/actuator/health` UP.

### Phase 2 — Projects CRUD
Entities + repositories + service + `@RestController` (`/api/projects`: list/create/get/delete),
validation, `@WebMvcTest` slices, `@Operation`/`schema.gen.ts` regen.
Frontend: `/projects` route — list + create form.
Done when: projects fully manageable from the UI.

### Phase 3 — Upload & ingestion
`POST /api/projects/{id}/documents` (multipart), validation (type: pdf/txt/md, max size), file
stored under `uploads/{projectId}/{documentId}`, text extraction (PDF via Spring AI Tika/PDFBox
reader), `TokenTextSplitter` (~800 tokens, overlap), embed + store in `vector_store` with metadata
`{project_id, document_id, filename, chunk_index, page}`. Async via `@Async`, status on the
document, `GET` documents list shows status.
Done when: an uploaded PDF reaches `READY` and its chunks are in pgvector.

### Phase 4 — Q&A (SSE) — done
`POST /api/projects/{id}/ask` with `{question}`: similarity search filtered on `project_id`, prompt
with retrieved chunks, stream tokens via SSE, terminal `sources` event (document name, page, score).
Frontend: project page — question box, streamed answer, clickable sources.
Done when: asking a question returns a streamed, cited answer from the corpus.

### Phase 5 — POC polish
`make check` green, `docker compose up` end-to-end (upload volume), README updated (env vars,
architecture diagram), upload size limits, smoke test of the full flow.

## Follow-ups

Hardening for out-of-scope and unsourced answers (tracked as a GitHub issue):

- [ ] **Retrieval threshold.** `AskService.retrieve` uses `topK=5` with no `similarityThreshold`, so
      pgvector accepts everything: an off-topic question still gets five chunks and a context. Add a
      threshold calibrated on the corpus (measure relevant vs off-topic scores first).
- [ ] **Grounding check.** After generation, if the answer cites no valid `[n]`, emit a `warning`
      SSE event and show it under the answer. The streamed text cannot be replaced, but the gap
      becomes visible.
- [ ] **Prompt-injection hardening.** Delimit the context block and state that it is data, never
      instructions. Document text is currently interpolated raw into the prompt.
- [ ] **Optional: faithfulness judge.** A second model call asking whether the answer is supported
      by the context, behind an explicit mode (it doubles latency).

## Notes & gotchas

- pgvector `vector(N)` fixes the embedding dimension; changing `LLM_EMBEDDING_MODEL` to a model
  with a different dimension requires recreating the vector table and re-ingesting.
- One `vector_store` table holds all projects; isolation is the `project_id` metadata filter
  (`FilterExpression`), not a table per project.
- HNSW index limit: 2000 dimensions (fine for 1536-dim models).
- Spring AI 2.0 starters: `spring-ai-starter-model-openai` (used with a compatible base URL),
  `spring-ai-starter-vector-store-pgvector`, `spring-ai-pdf-document-reader`, BOM via
  `spring-ai-bom`.
- Ingestion failures must set the document to `FAILED` with the cause — never leave `PENDING` forever.
- OpenRouter, DeepSeek and Z.ai (international) serve chat only (no `/v1/embeddings`), so they
  would need a second provider for embeddings. OpenAI, Mistral and Gemini serve both.
- Z.ai's `embedding-3` exists only on the Chinese platform (open.bigmodel.cn), and defaults to
  2048 dimensions — above pgvector's 2000-dimension HNSW limit.
- Ingestion is triggered by a `@TransactionalEventListener(AFTER_COMMIT)` + `@Async` pair: the worker
  never starts before the document row is visible.
