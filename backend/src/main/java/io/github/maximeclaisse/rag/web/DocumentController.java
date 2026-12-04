package io.github.maximeclaisse.rag.web;

import io.github.maximeclaisse.rag.document.Document;
import io.github.maximeclaisse.rag.document.DocumentService;
import io.github.maximeclaisse.rag.document.DocumentStage;
import io.github.maximeclaisse.rag.document.DocumentStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Documents")
@RestController
@RequestMapping("/api/projects/{projectId}/documents")
public class DocumentController {

    public record DocumentResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uuid")
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uuid")
            UUID projectId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String filename,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            DocumentStatus status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            DocumentStage stage,

            Long sizeBytes,
            String contentType,
            Integer chunkCount,
            String error,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant updatedAt) {

        static DocumentResponse from(Document document) {
            return new DocumentResponse(
                    document.getId(),
                    document.getProjectId(),
                    document.getFilename(),
                    document.getStatus(),
                    document.getStage(),
                    document.getSizeBytes(),
                    document.getContentType(),
                    document.getChunkCount(),
                    document.getError(),
                    document.getCreatedAt(),
                    document.getUpdatedAt());
        }
    }

    public record DocumentPageResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<DocumentResponse> items,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int page,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int size,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long totalElements,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int totalPages) {

        static DocumentPageResponse of(Page<Document> page) {
            return new DocumentPageResponse(
                    page.getContent().stream().map(DocumentResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    private final DocumentService documents;

    public DocumentController(DocumentService documents) {
        this.documents = documents;
    }

    /**
     * Accepts the file, stores it and answers 202: ingestion (extraction, chunking, embeddings) runs
     * in the background. Clients poll the list until the document is READY or FAILED.
     */
    @Operation(
            operationId = "uploadDocument",
            summary = "Upload a document (pdf, txt, md) and start its ingestion asynchronously")
    @ApiResponse(
            responseCode = "202",
            description = "Accepted: the file is stored and ingestion runs in the background")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<DocumentResponse> upload(
            @PathVariable UUID projectId, @RequestPart("file") MultipartFile file) {
        Document created = documents.upload(projectId, file);
        return ResponseEntity.accepted()
                .location(URI.create("/api/projects/" + projectId + "/documents/" + created.getId()))
                .body(DocumentResponse.from(created));
    }

    @Operation(operationId = "listDocuments", summary = "List a project's documents, newest first")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public DocumentPageResponse list(
            @PathVariable UUID projectId,
            @Parameter(description = "Zero-based page index") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, capped at 100") @RequestParam(defaultValue = "20") @Min(1) @Max(100)
                    int size) {
        return DocumentPageResponse.of(documents.list(projectId, page, size));
    }

    @Operation(operationId = "getDocument", summary = "Get one document of a project")
    @GetMapping(value = "/{documentId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public DocumentResponse get(@PathVariable UUID projectId, @PathVariable UUID documentId) {
        return DocumentResponse.from(documents.get(projectId, documentId));
    }

    /** Re-runs ingestion, e.g. after a provider outage or to re-chunk with new settings. */
    @Operation(operationId = "reprocessDocument", summary = "Re-run ingestion for a document")
    @ApiResponse(responseCode = "202", description = "Accepted: ingestion restarted in the background")
    @PostMapping(value = "/{documentId}/reprocess", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<DocumentResponse> reprocess(@PathVariable UUID projectId, @PathVariable UUID documentId) {
        Document document = documents.reprocess(projectId, documentId);
        return ResponseEntity.accepted()
                .location(URI.create("/api/projects/" + projectId + "/documents/" + documentId))
                .body(DocumentResponse.from(document));
    }

    @Operation(operationId = "deleteDocument", summary = "Delete a document and its chunks")
    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> delete(@PathVariable UUID projectId, @PathVariable UUID documentId) {
        documents.delete(projectId, documentId);
        return ResponseEntity.noContent().build();
    }
}
