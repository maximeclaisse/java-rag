# syntax=docker/dockerfile:1

# ---- Build: install, type-check and build the static bundle -----------------
FROM node:22-alpine AS build
WORKDIR /app
# pnpm version comes from the "packageManager" field of package.json.
RUN corepack enable
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml .npmrc ./
RUN pnpm install --frozen-lockfile
COPY . .
RUN pnpm typecheck && pnpm build

# ---- Runtime: nginx serves the static bundle and proxies /api to the backend -
FROM nginx:stable-alpine
# Remove the default welcome page: without it, "/" would be served by nginx's index.html
# instead of falling back to the SPA shell.
RUN rm -rf /usr/share/nginx/html/*
COPY nginx.conf /etc/nginx/conf.d/default.conf
# TanStack Start in SPA mode: a prerendered shell (_shell.html) plus hashed assets.
COPY --from=build /app/dist/client /usr/share/nginx/html
EXPOSE 80
