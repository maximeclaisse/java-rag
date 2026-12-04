package io.github.maximeclaisse.rag.web;

import io.github.maximeclaisse.rag.project.Project;
import io.github.maximeclaisse.rag.project.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Projects")
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    public record CreateProjectRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotBlank @Size(max = 200)
            String name) {}

    public record ProjectResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uuid")
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt) {
        static ProjectResponse from(Project project) {
            return new ProjectResponse(project.getId(), project.getName(), project.getCreatedAt());
        }
    }

    /**
     * A page of projects. Spring's {@code Page} is deliberately not serialized: its JSON shape is
     * an implementation detail, while this record is the contract the TypeScript client is built
     * from.
     */
    public record ProjectPageResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<ProjectResponse> items,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int page,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int size,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long totalElements,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int totalPages) {

        static ProjectPageResponse of(Page<Project> page) {
            return new ProjectPageResponse(
                    page.getContent().stream().map(ProjectResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    private final ProjectService projects;

    public ProjectController(ProjectService projects) {
        this.projects = projects;
    }

    @Operation(operationId = "listProjects", summary = "List projects, newest first, paginated")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ProjectPageResponse list(
            @Parameter(description = "Zero-based page index") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, capped at 100") @RequestParam(defaultValue = "20") @Min(1) @Max(100)
                    int size) {
        return ProjectPageResponse.of(projects.list(page, size));
    }

    @Operation(operationId = "createProject", summary = "Create a project")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ProjectResponse> create(@Valid @RequestBody CreateProjectRequest request) {
        Project created = projects.create(request.name());
        return ResponseEntity.created(URI.create("/api/projects/" + created.getId()))
                .body(ProjectResponse.from(created));
    }

    @Operation(operationId = "getProject", summary = "Get a project by id")
    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ProjectResponse get(@PathVariable UUID id) {
        return ProjectResponse.from(projects.get(id));
    }

    @Operation(operationId = "deleteProject", summary = "Delete a project and its documents")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        projects.delete(id);
        return ResponseEntity.noContent().build();
    }
}
