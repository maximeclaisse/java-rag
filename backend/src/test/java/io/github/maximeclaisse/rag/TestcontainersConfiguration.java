package io.github.maximeclaisse.rag;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Starts a real pgvector PostgreSQL for integration tests, wired to the application's DataSource
 * via {@link ServiceConnection}. Tests then exercise Flyway migrations, the pgvector schema and
 * health indicators against a throwaway database instead of a shared instance.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("pgvector/pgvector:pg17");
    }
}
