package io.github.maximeclaisse.rag.document;

import java.util.UUID;

/** Published once the upload transaction commits, so ingestion never runs before the row exists. */
public record DocumentUploadedEvent(UUID documentId) {}
