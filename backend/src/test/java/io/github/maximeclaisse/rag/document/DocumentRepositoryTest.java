package io.github.maximeclaisse.rag.document;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.maximeclaisse.rag.TestcontainersConfiguration;
import io.github.maximeclaisse.rag.project.Project;
import io.github.maximeclaisse.rag.project.ProjectRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class DocumentRepositoryTest {

    @Autowired
    DocumentRepository documents;

    @Autowired
    ProjectRepository projects;

    @Test
    void savesAndFindsDocumentsByProject() {
        UUID projectId = newProject("with-docs");
        UUID otherProjectId = newProject("other");
        documents.save(pending(projectId, "a.txt"));
        documents.save(pending(otherProjectId, "b.txt"));

        assertThat(documents.findByProjectId(projectId, PageRequest.of(0, 20)).getTotalElements())
                .isEqualTo(1);
        assertThat(documents.findAllByProjectId(projectId))
                .singleElement()
                .extracting(Document::getFilename)
                .isEqualTo("a.txt");
    }

    @Test
    void persistsStatusTransitionsAndChunkCount() {
        Document document = documents.save(pending(newProject("p"), "a.txt"));

        document.markReady(7);
        documents.save(document);

        Document reloaded = documents.findById(document.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(reloaded.getStage()).isEqualTo(DocumentStage.READY);
        assertThat(reloaded.getChunkCount()).isEqualTo(7);
        assertThat(reloaded.getProcessedAt()).isNotNull();
    }

    @Test
    void persistsTheStageReachedBeforeAFailure() {
        Document document = documents.save(pending(newProject("p"), "a.txt"));

        document.markStage(DocumentStage.EMBEDDING);
        documents.save(document);
        document.markFailed("rate limited");
        documents.save(document);

        Document reloaded = documents.findById(document.getId()).orElseThrow();
        assertThat(reloaded.getStage()).isEqualTo(DocumentStage.EMBEDDING);
        assertThat(reloaded.getStatus()).isEqualTo(DocumentStatus.FAILED);
    }

    @Test
    void persistsFailuresWithTheirCause() {
        Document document = documents.save(pending(newProject("p"), "a.txt"));

        document.markFailed("provider unavailable");
        documents.save(document);

        Document reloaded = documents.findById(document.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(reloaded.getError()).isEqualTo("provider unavailable");
    }

    @Test
    void deletingTheProjectCascadesToItsDocuments() {
        UUID projectId = newProject("to-delete");
        documents.save(pending(projectId, "a.txt"));

        projects.deleteById(projectId);

        assertThat(documents.findAllByProjectId(projectId)).isEmpty();
    }

    private UUID newProject(String name) {
        return projects.save(Project.create(name)).getId();
    }

    private static Document pending(UUID projectId, String filename) {
        return Document.pending(UUID.randomUUID(), projectId, filename, "text/plain", 2, projectId + "/" + filename);
    }
}
