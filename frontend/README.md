# java-rag front-end

A thin client for the Spring Boot backend: TanStack Start in SPA mode (React, Vite, pnpm).
The production build is static files served by nginx, which also proxies `/api/**` to the backend.

```bash
pnpm install
pnpm dev        # http://localhost:3000, expects the backend on http://localhost:8080
pnpm lint && pnpm typecheck && pnpm build
```

- `src/api/schema.gen.ts` is generated from the backend's OpenAPI contract: run `make openapi`
  from the repository root, never edit it by hand.
- Edit `src/routes/index.tsx` to get started. Add route files under `src/routes`; TanStack Router
  updates `src/routeTree.gen.ts` for you.
