# AGENTS.md

Guidance for AI coding agents working in this repository.

## What this is

`java-rag`: a retrieval-augmented generation service written in Java (the learning goal), with a
thin React front-end. It is a monorepo with two build systems and one release.

## Layout and commands

| Path         | What                                                  | Build                                 | Test and check                                                     |
| ------------ | ----------------------------------------------------- | ------------------------------------- | ------------------------------------------------------------------ |
| `backend/`   | Spring Boot 4, Java 21, Gradle (Kotlin DSL)           | `./backend/gradlew -p backend build`  | `./backend/gradlew -p backend test` (JUnit 5, MockMvc)             |
| `frontend/`  | TanStack Start in SPA mode, React 19, Vite, pnpm      | `pnpm --dir frontend build`           | `pnpm --dir frontend lint`, `pnpm --dir frontend typecheck`        |

`make` lists every target: `make dev`, `make test`, `make fmt`, `make check`, `make up`. There is
no global Gradle or pnpm workspace: always go through the Gradle wrapper and `pnpm --dir frontend`.

## Rules

1. **One coupling point: the OpenAPI contract.** The backend is code-first (springdoc). After
   changing anything under `backend/src/main/java/.../web/` or `config/`, run `make openapi` and
   commit `frontend/src/api/schema.gen.ts`. Never edit that file or
   `frontend/src/routeTree.gen.ts` by hand.
2. **The front-end is a thin client.** TanStack Start runs in SPA mode: no server functions, no
   server routes, no SSR-only API. It only talks to `/api/**`, through `src/api/client.ts`
   (openapi-fetch, typed by the generated contract).
3. **Every backend endpoint lives under `/api`** and in the `...rag.web` package. That is the only
   path nginx and the Vite dev server proxy, and the only package springdoc documents.
4. **New endpoints follow `StatusController`:** controller in `web/`, records for request and
   response bodies, `produces = MediaType.APPLICATION_JSON_VALUE`, an `@Operation` with an explicit
   `operationId`, and a `@WebMvcTest` next to it.
5. **Native tools only.** Gradle for Java, pnpm for TypeScript. Do not add Nx, Turborepo or Bazel.
6. **Formatting.** Spotless (palantir-java-format) for Java, Prettier and ESLint for TypeScript.
   Run `make fmt` before committing: `./gradlew build` fails on unformatted Java.
7. **Tests.** `@WebMvcTest` slices for controllers. `@SpringBootTest` only for what needs the whole
   context.
