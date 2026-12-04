package io.github.maximeclaisse.rag.document;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * An uploaded document and the state of its ingestion.
 *
 * <p>Like {@link io.github.maximeclaisse.rag.project.Project}, it implements {@link Persistable}:
 * ids are assigned by the application, and Spring Data JDBC would otherwise treat a non-null id as
 * "already persisted" and issue an UPDATE instead of an INSERT.
 */
@Table("documents")
public class Document implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column("project_id")
    private UUID projectId;

    private String filename;

    @Column("content_type")
    private String contentType;

    @Column("size_bytes")
    private Long sizeBytes;

    private DocumentStatus status;

    private DocumentStage stage;

    private String error;

    @Column("storage_path")
    private String storagePath;

    @Column("chunk_count")
    private Integer chunkCount;

    @Column("created_at")
    private Instant createdAt;

    @Column("updated_at")
    private Instant updatedAt;

    @Column("processed_at")
    private Instant processedAt;

    @Transient
    private boolean isNew;

    protected Document() {
        // used by Spring Data when loading a row
    }

    public static Document pending(
            UUID id, UUID projectId, String filename, String contentType, long sizeBytes, String storagePath) {
        Document document = new Document();
        document.id = id;
        document.projectId = projectId;
        document.filename = filename;
        document.contentType = contentType;
        document.sizeBytes = sizeBytes;
        document.storagePath = storagePath;
        document.status = DocumentStatus.PENDING;
        document.stage = DocumentStage.UPLOADED;
        document.createdAt = Instant.now();
        document.updatedAt = document.createdAt;
        document.isNew = true;
        return document;
    }

    /** Advances the stepper. Persisted immediately so the UI can follow the pipeline live. */
    public void markStage(DocumentStage stage) {
        this.isNew = false;
        this.stage = stage;
        this.updatedAt = Instant.now();
    }

    public void markReady(int chunks) {
        this.isNew = false;
        this.status = DocumentStatus.READY;
        this.stage = DocumentStage.READY;
        this.chunkCount = chunks;
        this.error = null;
        this.processedAt = Instant.now();
        this.updatedAt = this.processedAt;
    }

    public void markFailed(String reason) {
        this.isNew = false;
        this.status = DocumentStatus.FAILED;
        this.error = reason;
        this.processedAt = Instant.now();
        this.updatedAt = this.processedAt;
    }

    /** Puts a failed (or already ingested) document back in the queue. */
    public void resetForReprocessing() {
        this.status = DocumentStatus.PENDING;
        this.stage = DocumentStage.UPLOADED;
        this.error = null;
        this.chunkCount = null;
        this.processedAt = null;
        this.updatedAt = Instant.now();
    }

    /** Called once the row exists: a later save must be an UPDATE, not another INSERT. */
    public void markPersisted() {
        this.isNew = false;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public String getFilename() {
        return filename;
    }

    public String getContentType() {
        return contentType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public DocumentStatus getStatus() {
        return status;
    }

    public DocumentStage getStage() {
        return stage;
    }

    public String getError() {
        return error;
    }

    public String getStoragePath() {
        return storagePath;
    }

    public Integer getChunkCount() {
        return chunkCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
