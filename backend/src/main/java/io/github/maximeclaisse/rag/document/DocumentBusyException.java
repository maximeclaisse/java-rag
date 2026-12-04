package io.github.maximeclaisse.rag.document;

import java.util.UUID;

/** Raised when a document is still being ingested: re-running it would duplicate the work. */
public class DocumentBusyException extends RuntimeException {

    public DocumentBusyException(UUID id) {
        super("Document is already being ingested: " + id);
    }
}
