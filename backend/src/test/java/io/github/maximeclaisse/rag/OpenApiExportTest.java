package io.github.maximeclaisse.rag;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Not a regression test but a build step: it asks the application for its OpenAPI description and
 * writes it to {@code build/openapi/openapi.yaml}. {@code make openapi} then turns that file into
 * the typed client used by {@code frontend/}.
 */
@Tag("openapi-export")
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiExportTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exportsOpenApiYaml() throws Exception {
        String spec = mockMvc.perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        Path target = Path.of(System.getProperty("openapi.export.path", "build/openapi/openapi.yaml"));
        Files.createDirectories(target.getParent());
        Files.writeString(target, spec);
    }
}
