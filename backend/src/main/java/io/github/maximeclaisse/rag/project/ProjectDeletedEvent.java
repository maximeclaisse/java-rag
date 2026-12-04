package io.github.maximeclaisse.rag.project;

import java.util.UUID;

/** Published before a project row is deleted, so its documents and vectors can be cleaned up. */
public record ProjectDeletedEvent(UUID projectId) {}
