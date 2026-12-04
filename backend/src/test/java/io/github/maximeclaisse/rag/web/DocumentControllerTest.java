package io.github.maximeclaisse.rag.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.maximeclaisse.rag.document.Document;
import io.github.maximeclaisse.rag.document.DocumentBusyException;
import io.github.maximeclaisse.rag.document.DocumentNotFoundException;
import io.github.maximeclaisse.rag.document.DocumentService;
import io.github.maximeclaisse.rag.document.UnsupportedDocumentTypeException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DocumentController.class)
class DocumentControllerTest {

    private static final UUID PROJECT_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DocumentService documents;

    @Test
    void uploadReturns202WithLocation() throws Exception {
        Document document =
                Document.pending(UUID.randomUUID(), PROJECT_ID, "notes.txt", "text/plain", 2, PROJECT_ID + "/x.txt");
        when(documents.upload(eq(PROJECT_ID), any())).thenReturn(document);

        mockMvc.perform(multipart("/api/projects/{projectId}/documents", PROJECT_ID)
                        .file(new MockMultipartFile("file", "notes.txt", "text/plain", "hi".getBytes())))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", containsString("/documents/" + document.getId())))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.stage").value("UPLOADED"))
                .andExpect(jsonPath("$.filename").value("notes.txt"));
    }

    @Test
    void uploadRejectsUnsupportedType() throws Exception {
        when(documents.upload(eq(PROJECT_ID), any())).thenThrow(new UnsupportedDocumentTypeException("archive.zip"));

        mockMvc.perform(multipart("/api/projects/{projectId}/documents", PROJECT_ID)
                        .file(new MockMultipartFile("file", "archive.zip", "application/zip", "xx".getBytes())))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void listReturnsAPage() throws Exception {
        Document document =
                Document.pending(UUID.randomUUID(), PROJECT_ID, "notes.txt", "text/plain", 2, PROJECT_ID + "/x.txt");
        when(documents.list(PROJECT_ID, 0, 20)).thenReturn(new PageImpl<>(List.of(document), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/api/projects/{projectId}/documents", PROJECT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].filename").value("notes.txt"))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void listRejectsSizeAboveTheCap() throws Exception {
        mockMvc.perform(get("/api/projects/{projectId}/documents", PROJECT_ID).param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getReturns404ForUnknownDocument() throws Exception {
        UUID documentId = UUID.randomUUID();
        when(documents.get(PROJECT_ID, documentId)).thenThrow(new DocumentNotFoundException(documentId));

        mockMvc.perform(get("/api/projects/{projectId}/documents/{documentId}", PROJECT_ID, documentId))
                .andExpect(status().isNotFound());
    }

    @Test
    void reprocessReturns202() throws Exception {
        UUID documentId = UUID.randomUUID();
        Document document =
                Document.pending(documentId, PROJECT_ID, "notes.txt", "text/plain", 2, PROJECT_ID + "/x.txt");
        when(documents.reprocess(PROJECT_ID, documentId)).thenReturn(document);

        mockMvc.perform(post("/api/projects/{projectId}/documents/{documentId}/reprocess", PROJECT_ID, documentId))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.stage").value("UPLOADED"));
    }

    @Test
    void reprocessReturns409WhileIngesting() throws Exception {
        UUID documentId = UUID.randomUUID();
        when(documents.reprocess(PROJECT_ID, documentId)).thenThrow(new DocumentBusyException(documentId));

        mockMvc.perform(post("/api/projects/{projectId}/documents/{documentId}/reprocess", PROJECT_ID, documentId))
                .andExpect(status().isConflict());
    }

    @Test
    void deleteReturns204() throws Exception {
        mockMvc.perform(delete("/api/projects/{projectId}/documents/{documentId}", PROJECT_ID, UUID.randomUUID()))
                .andExpect(status().isNoContent());
    }
}
