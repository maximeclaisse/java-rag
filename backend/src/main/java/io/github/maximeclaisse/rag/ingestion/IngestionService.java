package io.github.maximeclaisse.rag.ingestion;

import io.github.maximeclaisse.rag.document.Document;
import io.github.maximeclaisse.rag.document.DocumentRepository;
import io.github.maximeclaisse.rag.document.DocumentStage;
import io.github.maximeclaisse.rag.document.FileStorage;
import io.github.maximeclaisse.rag.llm.ProviderFailure;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

/**
 * Extraction, chunking and embedding of an uploaded document.
 *
 * <p>Synchronous on purpose: it is the async listener's job to move it off the request thread. That
 * split keeps this class testable without threads or events.
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final DocumentRepository documents;
    private final TextExtractor extractor;
    private final FileStorage storage;
    private final VectorStore vectorStore;

    public IngestionService(
            DocumentRepository documents, TextExtractor extractor, FileStorage storage, VectorStore vectorStore) {
        this.documents = documents;
        this.extractor = extractor;
        this.storage = storage;
        this.vectorStore = vectorStore;
    }

    public void ingest(UUID documentId) {
        Document document = documents.findById(documentId).orElse(null);
        if (document == null) {
            log.warn("Document {} disappeared before ingestion", documentId);
            return;
        }

        try {
            // Each stage is persisted before the work starts, so the stepper shows the step that is
            // running — and the one that failed.
            advance(document, DocumentStage.EXTRACTING);
            Path file = storage.resolve(document.getStoragePath());
            List<org.springframework.ai.document.Document> pages = extractor.read(file, document.getFilename());

            advance(document, DocumentStage.CHUNKING);
            List<org.springframework.ai.document.Document> chunks = extractor.split(pages);

            advance(document, DocumentStage.EMBEDDING);
            // Re-running an ingestion (retry, crash) must not duplicate vectors.
            vectorStore.delete(new FilterExpressionBuilder()
                    .eq("documentId", document.getId().toString())
                    .build());

            vectorStore.add(withMetadata(chunks, document));
            document.markReady(chunks.size());
            log.info("Ingested document {} ({} chunks)", documentId, chunks.size());
        } catch (RuntimeException e) {
            log.error("Ingestion failed for document {}", documentId, e);
            document.markFailed(ProviderFailure.describe(e));
        }

        documents.save(document);
    }

    private void advance(Document document, DocumentStage stage) {
        document.markStage(stage);
        documents.save(document);
    }

    /**
     * Every chunk carries the metadata the rest of the pipeline filters on. The id must be a valid
     * UUID (pgvector stores it in a {@code uuid} column), and it is derived from the document id and
     * the chunk index so a re-run is stable and easy to trace back.
     */
    private static List<org.springframework.ai.document.Document> withMetadata(
            List<org.springframework.ai.document.Document> chunks, Document document) {
        List<org.springframework.ai.document.Document> enriched = new ArrayList<>(chunks.size());
        for (int index = 0; index < chunks.size(); index++) {
            org.springframework.ai.document.Document chunk = chunks.get(index);
            Map<String, Object> metadata = new HashMap<>(chunk.getMetadata());
            metadata.put("projectId", document.getProjectId().toString());
            metadata.put("documentId", document.getId().toString());
            metadata.put("filename", document.getFilename());
            metadata.put("chunkIndex", index);
            String chunkId = UUID.nameUUIDFromBytes((document.getId() + ":" + index).getBytes(StandardCharsets.UTF_8))
                    .toString();
            enriched.add(new org.springframework.ai.document.Document(chunkId, chunk.getText(), metadata));
        }
        return enriched;
    }
}
