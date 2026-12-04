package io.github.maximeclaisse.rag.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.maximeclaisse.rag.ask.AskService;
import io.github.maximeclaisse.rag.project.ProjectNotFoundException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AskController.class)
class AskControllerTest {

    private static final UUID PROJECT_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AskService askService;

    @Test
    void streamsTheAnswer() throws Exception {
        when(askService.ask(eq(PROJECT_ID), anyString(), any())).thenReturn(() -> {});

        mockMvc.perform(post("/api/projects/{projectId}/ask", PROJECT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Que dit le cours ?\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM));
    }

    @Test
    void rejectsABlankQuestion() throws Exception {
        mockMvc.perform(post("/api/projects/{projectId}/ask", PROJECT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returns404ForAnUnknownProject() throws Exception {
        when(askService.ask(eq(PROJECT_ID), anyString(), any())).thenThrow(new ProjectNotFoundException(PROJECT_ID));

        mockMvc.perform(post("/api/projects/{projectId}/ask", PROJECT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Que dit le cours ?\"}"))
                .andExpect(status().isNotFound());
    }
}
