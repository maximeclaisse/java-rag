package io.github.maximeclaisse.rag.project;

import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 100;

    /**
     * Total order: two projects created in the same millisecond would otherwise move between pages
     * from one request to the next. {@code id} is the tie-breaker.
     */
    private static final Sort NEWEST_FIRST =
            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));

    private final ProjectRepository repository;
    private final ApplicationEventPublisher events;

    public ProjectService(ProjectRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    public Page<Project> list(int page, int size) {
        Pageable pageable = PageRequest.of(clampPage(page), clampSize(size), NEWEST_FIRST);
        return repository.findAll(pageable);
    }

    public Project get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ProjectNotFoundException(id));
    }

    @Transactional
    public Project create(String name) {
        return repository.save(Project.create(name.trim()));
    }

    @Transactional
    public void delete(UUID id) {
        if (!repository.existsById(id)) {
            throw new ProjectNotFoundException(id);
        }
        // Published synchronously, inside this transaction: the document listener removes the
        // project's files and vectors before the row (and its cascade) disappears.
        events.publishEvent(new ProjectDeletedEvent(id));
        repository.deleteById(id);
    }

    private static int clampPage(int page) {
        return Math.max(page, 0);
    }

    /** Never trust the caller: an unbounded size is a trivial way to load the whole table. */
    private static int clampSize(int size) {
        if (size <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
