package com.acompanhaai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ShoppingListDtos {

    private ShoppingListDtos() {
    }

    public record CreateShoppingListRequest(@NotBlank(message = "Dê um nome para a lista.") @Size(max = 60) String name) {
    }

    public record AddShoppingListItemRequest(@NotBlank(message = "Escreva o produto.") @Size(max = 80) String name) {
    }

    public record ShoppingListItemResponse(UUID id, String name) {
    }

    public record ShoppingListResponse(UUID id, String name, Instant createdAt, List<ShoppingListItemResponse> items) {
    }
}
