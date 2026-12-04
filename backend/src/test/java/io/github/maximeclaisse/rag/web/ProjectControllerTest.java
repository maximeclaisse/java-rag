package io.github.maximeclaisse.rag.web;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.maximeclaisse.rag.project.Project;
import io.github.maximeclaisse.rag.project.ProjectNotFoundException;
import io.github.maximeclaisse.rag.project.ProjectService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProjectController.class)
class ProjectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projects;

    @Test
    void listReturnsAPage() throws Exception {
        Project project = Project.create("demo");
        when(projects.list(0, 20)).thenReturn(new PageImpl<>(List.of(project), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("demo"))
                .andExpect(jsonPath("$.items[0].id").value(project.getId().toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void listPassesTheRequestedPageAndSize() throws Exception {
        when(projects.list(2, 5)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(2, 5), 11));

        mockMvc.perform(get("/api/projects").param("page", "2").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void listRejectsSizeAboveTheCap() throws Exception {
        mockMvc.perform(get("/api/projects").param("size", "101")).andExpect(status().isBadRequest());
    }

    @Test
    void listRejectsNegativePage() throws Exception {
        mockMvc.perform(get("/api/projects").param("page", "-1")).andExpect(status().isBadRequest());
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        Project project = Project.create("demo");
        when(projects.create("demo")).thenReturn(project);

        mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"demo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(project.getId().toString()))
                .andExpect(jsonPath("$.name").value("demo"));
    }

    @Test
    void createRejectsBlankName() throws Exception {
        mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getReturns404ForUnknownProject() throws Exception {
        UUID id = UUID.randomUUID();
        when(projects.get(id)).thenThrow(new ProjectNotFoundException(id));

        mockMvc.perform(get("/api/projects/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void deleteReturns204() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(delete("/api/projects/{id}", id)).andExpect(status().isNoContent());
    }

    @Test
    void deleteReturns404ForUnknownProject() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new ProjectNotFoundException(id)).when(projects).delete(eq(id));

        mockMvc.perform(delete("/api/projects/{id}", id)).andExpect(status().isNotFound());
    }
}
