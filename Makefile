# Single entry point for the whole repository. Each technology keeps its own tools:
# Gradle for backend/, pnpm for frontend/. Run `make` to list the targets.

# Local secrets and overrides. `cp .env.example .env`, then fill LLM_API_KEY.
# `-include` keeps the build working when the file is absent; `export` forwards the values to
# `gradlew bootRun` (docker compose reads .env on its own).
-include .env
export

COMPOSE := docker compose
GRADLE := ./backend/gradlew -p backend
PNPM := pnpm --dir frontend

.DEFAULT_GOAL := help
.PHONY: help install openapi dev dev-backend dev-frontend test test-backend test-frontend fmt check up down logs

help: ## List the available targets
	@awk 'BEGIN {FS = ":.*##"; printf "Usage: make \033[36m<target>\033[0m\n"} /^[a-zA-Z0-9_-]+:.*##/ {printf "  \033[36m%-14s\033[0m %s\n", $$1, $$2}' $(MAKEFILE_LIST)

install: ## Install the frontend dependencies (Gradle installs itself through the wrapper)
	$(PNPM) install --frozen-lockfile

openapi: ## Regenerate the TypeScript client from the backend's OpenAPI contract
	$(GRADLE) openApiExport
	$(PNPM) openapi

dev: ## Run the backend and the frontend dev servers (Ctrl-C stops both)
	@$(MAKE) -j2 dev-backend dev-frontend

dev-backend:
	$(GRADLE) bootRun

dev-frontend:
	$(PNPM) dev

test: test-backend test-frontend ## Run the backend tests and the frontend static checks

test-backend:
	$(GRADLE) test

test-frontend:
	$(PNPM) lint
	$(PNPM) typecheck

fmt: ## Format all the code (Spotless for Java, Prettier for TypeScript)
	$(GRADLE) spotlessApply
	$(PNPM) format

check: ## Run everything the CI runs
	$(GRADLE) build
	$(PNPM) lint
	$(PNPM) typecheck
	$(PNPM) build
	@$(MAKE) --no-print-directory openapi
	@git diff --quiet -- frontend/src/api/schema.gen.ts || { echo "frontend/src/api/schema.gen.ts is out of date: run 'make openapi' and commit the result."; exit 1; }

up: ## Build and start the whole stack with Docker Compose
	$(COMPOSE) up --build --detach
	@echo "frontend   http://localhost:3000"
	@echo "backend    http://localhost:8080  (OpenAPI: /v3/api-docs.yaml, Swagger UI: /swagger-ui.html)"
	@echo "postgres   localhost:5433  (user rag, password rag, database rag)"

down: ## Stop the stack (run `docker compose down -v` instead to also delete the database)
	$(COMPOSE) down

logs: ## Follow the logs of the whole stack
	$(COMPOSE) logs --follow
