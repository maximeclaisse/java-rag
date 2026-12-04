package io.github.maximeclaisse.rag.project;

import java.util.UUID;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.ListPagingAndSortingRepository;

/**
 * Composition of two complementary surfaces, both rooted on the {@code Repository} marker:
 *
 * <ul>
 *   <li>{@link ListCrudRepository} extends {@code CrudRepository}: {@code save}, {@code delete},
 *       {@code deleteById}, {@code existsById}, {@code count}, {@code findById}.
 *   <li>{@link ListPagingAndSortingRepository}: {@code findAll(Pageable)} and {@code findAll(Sort)}.
 * </ul>
 *
 * This is the same shape as {@code JpaRepository}. No CRUD operation is lost: paging is additive.
 */
public interface ProjectRepository
        extends ListCrudRepository<Project, UUID>, ListPagingAndSortingRepository<Project, UUID> {}
