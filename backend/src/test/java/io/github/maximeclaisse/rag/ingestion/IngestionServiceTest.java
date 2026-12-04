package io.github.maximeclaisse.rag.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.maximeclaisse.rag.document.Document;
import io.github.maximeclaisse.rag.document.DocumentRepository;
import io.github.maximeclaisse.rag.document.DocumentStage;
import io.github.maximeclaisse.rag.document.DocumentStatus;
import io.github.maximeclaisse.rag.document.FileStorage;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.vectorstore.VectorStore;

@ExtendWith(MockitoExtension.class)
class IngestionServiceTest {

    private static final UUID DOCUMENT_ID = UUID.randomUUID();
    private static final UUID PROJECT_ID = UUID.randomUUID();

    @Mock
    private DocumentRepository documents;

    @Mock
    private TextExtractor extractor;

    @Mock
    private FileStorage storage;

    @Mock
    private VectorStore vectorStore;

    @InjectMocks
    private IngestionService ingestion;

    @Test
    void storesEveryChunkWithItsMetadata() {
        Document document = pendingDocument();
        when(documents.findById(DOCUMENT_ID)).thenReturn(Optional.of(document));
        when(storage.resolve(document.getStoragePath())).thenReturn(Path.of("/tmp/notes.txt"));
        when(extractor.read(any(Path.class), eq("notes.txt")))
                .thenReturn(List.of(new org.springframework.ai.document.Document("first")));
        when(extractor.split(anyList()))
                .thenReturn(List.of(
                        new org.springframework.ai.document.Document("first"),
                        new org.springframework.ai.document.Document("second")));

        ingestion.ingest(DOCUMENT_ID);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<org.springframework.ai.document.Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());

        List<org.springframework.ai.document.Document> chunks = captor.getValue();
        assertThat(chunks).hasSize(2);
        // Deterministic and a valid UUID: pgvector stores ids in a uuid column.
        assertThat(chunks.get(0).getId())
                .isEqualTo(
                        UUID.nameUUIDFromBytes((DOCUMENT_ID + ":0").getBytes()).toString());
        assertThat(chunks.get(0).getId()).matches("[0-9a-f-]{36}");
        assertThat(chunks.get(1).getMetadata())
                .containsEntry("projectId", PROJECT_ID.toString())
                .containsEntry("documentId", DOCUMENT_ID.toString())
                .containsEntry("filename", "notes.txt")
                .containsEntry("chunkIndex", 1);

        assertThat(document.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(document.getStage()).isEqualTo(DocumentStage.READY);
        assertThat(document.getChunkCount()).isEqualTo(2);
        verify(documents, atLeastOnce()).save(document);
    }

    @Test
    void deletesPreviousVectorsBeforeReingesting() {
        Document document = pendingDocument();
        when(documents.findById(DOCUMENT_ID)).thenReturn(Optional.of(document));
        when(storage.resolve(any())).thenReturn(Path.of("/tmp/notes.txt"));
        when(extractor.read(any(Path.class), eq("notes.txt")))
                .thenReturn(List.of(new org.springframework.ai.document.Document("only")));
        when(extractor.split(anyList())).thenReturn(List.of(new org.springframework.ai.document.Document("only")));

        ingestion.ingest(DOCUMENT_ID);

        verify(vectorStore).delete(any(org.springframework.ai.vectorstore.filter.Filter.Expression.class));
        verify(vectorStore).add(anyList());
    }

    @Test
    void marksTheDocumentFailedWhenExtractionThrows() {
        Document document = pendingDocument();
        when(documents.findById(DOCUMENT_ID)).thenReturn(Optional.of(document));
        when(storage.resolve(any())).thenReturn(Path.of("/tmp/notes.txt"));
        when(extractor.read(any(Path.class), eq("notes.txt")))
                .thenThrow(new IllegalStateException("provider unavailable"));

        ingestion.ingest(DOCUMENT_ID);

        assertThat(document.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(document.getStage()).isEqualTo(DocumentStage.EXTRACTING);
        assertThat(document.getError()).isEqualTo("provider unavailable");
        verify(vectorStore, never()).add(anyList());
        verify(documents, atLeastOnce()).save(document);
    }

    @Test
    void doesNothingWhenTheDocumentDisappeared() {
        when(documents.findById(DOCUMENT_ID)).thenReturn(Optional.empty());

        ingestion.ingest(DOCUMENT_ID);

        verify(vectorStore, never()).add(anyList());
        verify(documents, never()).save(any());
    }

    private static Document pendingDocument() {
        return Document.pending(
                DOCUMENT_ID, PROJECT_ID, "notes.txt", "text/plain", 5, PROJECT_ID + "/" + DOCUMENT_ID + ".txt");
    }
}
