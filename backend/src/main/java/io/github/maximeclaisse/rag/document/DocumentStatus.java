package io.github.maximeclaisse.rag.document;

/** Lifecycle of an uploaded document. Stored as its name in the {@code documents.status} column. */
public enum DocumentStatus {
    /** Stored on disk, waiting for (or running) ingestion. */
    PENDING,
    /** Text extracted, chunked, embedded and stored in the vector store. */
    READY,
    /** Ingestion failed; {@code error} carries the cause. */
    FAILED
}
