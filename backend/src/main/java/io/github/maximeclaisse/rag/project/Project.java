package io.github.maximeclaisse.rag.project;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("projects")
public class Project implements Persistable<UUID> {

    @Id
    @Column("id")
    private final UUID id;

    @Column("name")
    private String name;

    @Column("created_at")
    private Instant createdAt;

    /**
     * Spring Data JDBC treats an entity with a non-null {@code @Id} as already persisted and
     * would issue an UPDATE (matching 0 rows) instead of an INSERT. We assign UUIDs ourselves,
     * so we tell Spring Data explicitly whether this instance is new.
     */
    @Transient
    private boolean isNew;

    public Project(UUID id, String name, Instant createdAt) {
        this.id = id;
        this.name = name;
        this.createdAt = createdAt;
        this.isNew = false;
    }

    public static Project create(String name) {
        Project project = new Project(UUID.randomUUID(), name, Instant.now());
        project.isNew = true;
        return project;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public String getName() {
        return name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
