# java-rag

A retrieval-augmented generation (RAG) service written in Java, with a thin React front-end.

**Status: working end to end.** Projects, document ingestion (extract, chunk, embed), retrieval and
streamed, cited answers are implemented and tested. The evaluation harness and the answer guards
are the next step: see [Roadmap](#roadmap) and [ROADMAP.md](ROADMAP.md).

## Why this shape

- **Java is the point.** The backend is a Spring Boot service (Java 21, Gradle): ingestion,
  retrieval and generation live there, and the evaluation harness will too.
- **The front-end is a thin client.** A TanStack Start app in SPA mode: static files, no Node
  server at runtime, and nothing but a generated API client to talk to the backend.
- **One contract.** The backend is code-first: springdoc exposes its OpenAPI description and the
  TypeScript client is generated from it (`make openapi`). Changing a controller breaks the
  front-end type-check until the client is regenerated, locally as well as in CI.
- **Native tools only.** Gradle for Java, pnpm for TypeScript, a `Makefile` as the single entry
  point. No Nx, Turborepo or Bazel.
- **Same origin everywhere.** The browser only calls `/api/**`. The Vite dev server (development)
  and nginx (Docker) proxy that path to the backend, so there is no CORS configuration.

## Architecture

```mermaid
flowchart LR
    subgraph browser[Browser]
        ui[React SPA<br/>TanStack Start, SPA mode]
    end
    subgraph compose[docker compose]
        nginx[nginx<br/>static files + /api proxy]
        api[Spring Boot<br/>Java 21]
        db[(PostgreSQL<br/>+ pgvector)]
    end
    ui -->|/api/**| nginx
    nginx --> api
    api -->|ingestion, retrieval| db
```

## Layout

| Path        | What                                                | Build and check                                            |
| ----------- | --------------------------------------------------- | ---------------------------------------------------------- |
| `backend/`  | Spring Boot 4 service, Java 21, Gradle (Kotlin DSL) | `cd backend && ./gradlew build`                            |
| `frontend/` | TanStack Start (SPA mode), React 19, Vite, pnpm     | `cd frontend && pnpm lint && pnpm typecheck && pnpm build`  |
| root        | `docker-compose.yml`, `Makefile`, CI in `.github/`  | `make`                                                      |

## Requirements

- Docker with Compose: the only requirement to run the stack.
- To develop: JDK 21 (Gradle downloads it if the machine only has another JDK), Node.js 22.12 or
  newer, pnpm 11.

## Run the stack

```bash
cp .env.example .env   # then set LLM_API_KEY
make up
```

- Front-end: http://localhost:3000
- Backend: http://localhost:8080 (OpenAPI: `/v3/api-docs.yaml`, Swagger UI: `/swagger-ui.html`)
- PostgreSQL: `localhost:5433`, user `rag`, password `rag`, database `rag`

The stack boots without a key, but ingestion then fails at the `EMBEDDING` stage: the startup log
says so explicitly, and the document is marked `FAILED` with the provider error. Defaults target
OpenAI (chat and embeddings through one key); any OpenAI-compatible provider works through
`LLM_BASE_URL`, `LLM_CHAT_MODEL`, `LLM_EMBEDDING_MODEL` and `EMBEDDING_DIMENSIONS`.

`make down` stops the stack. `docker compose down -v` also deletes the database.

## Develop

```bash
make install   # front-end dependencies (Gradle installs itself through the wrapper)
make dev       # backend on :8080 + front-end on :3000, with hot reload
make test      # backend tests + front-end lint and type-check
make fmt       # Spotless (Java) + Prettier (TypeScript)
make check     # everything the CI runs
```

### Changing the API

1. Change a controller in `backend/src/main/java/io/github/maximeclaisse/rag/web/`.
2. Run `make openapi`. It exports `backend/build/openapi/openapi.yaml` and regenerates
   `frontend/src/api/schema.gen.ts`.
3. Commit both. CI fails if the committed client is out of date.

## What it looks like

A project page: the documents on the left with their ingestion status, the streamed answer and
the passages it cites on the right.

![Project page: documents list and grounded answer](docs/project-page.png)

## Roadmap

Implemented:

- [x] Projects: paginated CRUD, validation, typed errors
- [x] Documents: PDF/TXT/MD upload, async ingestion with per-stage status, retry, delete
- [x] Ingestion: chunk with token boundaries, embed, store in PostgreSQL with pgvector
- [x] Retrieval and generation: `POST /api/projects/{id}/ask`, streamed answer over SSE
- [x] Citations: every answer lists the chunks it was grounded on, with file and page

Next:

- [ ] Evaluation: a small labelled set, retrieval and faithfulness graded separately
- [ ] Retrieval threshold: today `topK=5` accepts every chunk, so an off-topic question still gets
      a context instead of a refusal
- [ ] Citation validation: the prompt asks for `[n]`, but nothing checks that the cited chunks exist
- [ ] Prompt-injection hardening: the context is interpolated raw, so document text can act as
      instructions

Decisions and phase-by-phase detail live in [ROADMAP.md](ROADMAP.md).
