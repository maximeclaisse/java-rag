package io.github.maximeclaisse.rag.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadata of the OpenAPI contract consumed by {@code frontend/} (exported by OpenApiExportTest).
 *
 * <p>The single server is relative on purpose: the frontend calls {@code /api} on its own origin,
 * so the contract must not advertise a host.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info().title("java-rag-backend API").version("v1"))
                .servers(List.of(new Server().url("/").description("Same origin as this document")));
    }
}
