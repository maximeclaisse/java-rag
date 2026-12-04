package io.github.maximeclaisse.rag.ingestion;

import io.github.maximeclaisse.rag.document.DocumentUploadedEvent;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges the upload transaction to ingestion: the event is consumed only after the document row
 * is committed, and on a separate thread so the HTTP request returns 202 immediately.
 */
@Component
public class AsyncIngestionListener {

    private final IngestionService ingestion;

    public AsyncIngestionListener(IngestionService ingestion) {
        this.ingestion = ingestion;
    }

    @Async("ingestionExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDocumentUploaded(DocumentUploadedEvent event) {
        ingestion.ingest(event.documentId());
    }
}
