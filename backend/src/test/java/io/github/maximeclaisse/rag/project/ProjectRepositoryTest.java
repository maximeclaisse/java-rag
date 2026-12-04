package io.github.maximeclaisse.rag.project;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.maximeclaisse.rag.TestcontainersConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/**
 * Guards the persistence mapping and paging against a real PostgreSQL/pgvector instance — in
 * particular the generated-id handling of {@link Project} and the page ordering.
 */
@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, ProjectService.class})
class ProjectRepositoryTest {

    @Autowired
    ProjectRepository repository;

    @Autowired
    ProjectService service;

    @Test
    void savedProjectCanBeReadBack() {
        Project saved = repository.save(Project.create("roundtrip"));

        UUID id = saved.getId();
        assertThat(repository.findById(id))
                .isPresent()
                .get()
                .extracting(Project::getName)
                .isEqualTo("roundtrip");
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void pagesAreOrderedNewestFirstAndCounted() {
        List<Project> created = List.of(
                repository.save(Project.create("first")),
                repository.save(Project.create("second")),
                repository.save(Project.create("third")));

        Page<Project> firstPage = service.list(0, 2);
        Page<Project> secondPage = service.list(1, 2);

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent()).hasSize(2);
        assertThat(secondPage.getContent()).hasSize(1);

        List<Project> all = List.of(
                firstPage.getContent().get(0),
                firstPage.getContent().get(1),
                secondPage.getContent().get(0));

        // Same set of rows as inserted, no duplicate or missing across page boundaries.
        assertThat(all)
                .extracting(Project::getId)
                .containsExactlyInAnyOrderElementsOf(
                        created.stream().map(Project::getId).toList());

        // Newest first: createdAt never increases as we walk the pages.
        List<Instant> timestamps = all.stream().map(Project::getCreatedAt).toList();
        assertThat(timestamps).isSortedAccordingTo((a, b) -> b.compareTo(a));
    }

    @Test
    void sizeIsCappedAndPageIsClamped() {
        Page<Project> clamped = service.list(-3, 0);

        assertThat(clamped.getNumber()).isZero();
        assertThat(clamped.getSize()).isEqualTo(ProjectService.DEFAULT_PAGE_SIZE);
        assertThat(service.list(0, 10_000).getSize()).isEqualTo(ProjectService.MAX_PAGE_SIZE);
    }

    @Test
    void deleteRemovesTheRow() {
        Project saved = repository.save(Project.create("to-delete"));

        service.delete(saved.getId());

        assertThat(repository.findById(saved.getId())).isEmpty();
        assertThat(repository.count()).isZero();
    }

    @Test
    void pageRequestIsZeroBased() {
        repository.save(Project.create("only"));
        assertThat(repository.findAll(PageRequest.of(0, 20)).getNumber()).isZero();
    }
}
