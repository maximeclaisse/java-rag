package io.github.maximeclaisse.rag.document;

import io.github.maximeclaisse.rag.project.ProjectDeletedEvent;
import io.github.maximeclaisse.rag.project.ProjectNotFoundException;
import io.github.maximeclaisse.rag.project.ProjectRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "txt", "md");
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final Sort NEWEST_FIRST =
            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));

    private final DocumentRepository documents;
    private final ProjectRepository projects;
    private final FileStorage storage;
    private final VectorStore vectorStore;
    private final ApplicationEventPublisher events;

    public DocumentService(
            DocumentRepository documents,
            ProjectRepository projects,
            FileStorage storage,
            VectorStore vectorStore,
            ApplicationEventPublisher events) {
        this.documents = documents;
        this.projects = projects;
        this.storage = storage;
        this.vectorStore = vectorStore;
        this.events = events;
    }

    public Page<Document> list(UUID projectId, int page, int size) {
        requireProject(projectId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size), NEWEST_FIRST);
        return documents.findByProjectId(projectId, pageable);
    }

    public Document get(UUID projectId, UUID documentId) {
        return documents
                .findByIdAndProjectId(documentId, projectId)
                .orElseThrow(() -> new DocumentNotFoundException(documentId));
    }

    /**
     * Stores the file and its row, then publishes an event consumed after commit: ingestion must
     * never start on a row the rest of the application cannot see yet.
     */
    @Transactional
    public Document upload(UUID projectId, MultipartFile file) {
        requireProject(projectId);
        validate(file);

        String filename = displayName(file.getOriginalFilename());
        UUID documentId = UUID.randomUUID();
        String storagePath = storage.store(projectId, documentId, filename, file);

        Document document =
                Document.pending(documentId, projectId, filename, file.getContentType(), file.getSize(), storagePath);
        documents.save(document);
        document.markPersisted();

        events.publishEvent(new DocumentUploadedEvent(documentId));
        return document;
    }

    /**
     * Puts a document back in the queue: a FAILED one (after fixing the provider key, say) or a
     * READY one (to re-chunk with new settings). Vectors are replaced, not duplicated.
     */
    @Transactional
    public Document reprocess(UUID projectId, UUID documentId) {
        Document document = get(projectId, documentId);
        if (document.getStatus() == DocumentStatus.PENDING) {
            throw new DocumentBusyException(documentId);
        }
        document.resetForReprocessing();
        documents.save(document);
        events.publishEvent(new DocumentUploadedEvent(document.getId()));
        return document;
    }

    @Transactional
    public void delete(UUID projectId, UUID documentId) {
        Document document = get(projectId, documentId);
        vectorStore.delete(eq("documentId", document.getId().toString()));
        storage.delete(document.getStoragePath());
        documents.deleteById(document.getId());
    }

    /** Runs inside the project deletion transaction, before the project row disappears. */
    @EventListener
    @Transactional
    public void onProjectDeleted(ProjectDeletedEvent event) {
        deleteAllForProject(event.projectId());
    }

    private void deleteAllForProject(UUID projectId) {
        vectorStore.delete(eq("projectId", projectId.toString()));
        List<Document> all = documents.findAllByProjectId(projectId);
        all.forEach(document -> storage.delete(document.getStoragePath()));
        documents.deleteAll(all);
    }

    private void requireProject(UUID projectId) {
        if (!projects.existsById(projectId)) {
            throw new ProjectNotFoundException(projectId);
        }
    }

    private static void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidDocumentException("The uploaded file is empty");
        }
        String filename = displayName(file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(FileStorage.extension(filename))) {
            throw new UnsupportedDocumentTypeException(filename);
        }
    }

    private static String displayName(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "document";
        }
        // Keep only the last segment: a browser may send a path, never trust it.
        String name = originalFilename.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        String last = slash >= 0 ? name.substring(slash + 1) : name;
        return last.isBlank() ? "document" : last.trim();
    }

    private static int clampSize(int size) {
        if (size <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private static org.springframework.ai.vectorstore.filter.Filter.Expression eq(String field, String value) {
        return new FilterExpressionBuilder().eq(field, value).build();
    }
}
