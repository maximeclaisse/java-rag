package io.github.maximeclaisse.rag.document;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.ListPagingAndSortingRepository;

public interface DocumentRepository
        extends ListCrudRepository<Document, UUID>, ListPagingAndSortingRepository<Document, UUID> {

    Page<Document> findByProjectId(UUID projectId, Pageable pageable);

    List<Document> findAllByProjectId(UUID projectId);

    Optional<Document> findByIdAndProjectId(UUID id, UUID projectId);
}
