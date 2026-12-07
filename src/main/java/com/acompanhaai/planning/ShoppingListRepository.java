package com.acompanhaai.planning;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShoppingListRepository extends JpaRepository<ShoppingList, UUID> {

    @EntityGraph(attributePaths = "items")
    List<ShoppingList> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @EntityGraph(attributePaths = "items")
    Optional<ShoppingList> findByIdAndUserId(UUID id, UUID userId);
}
