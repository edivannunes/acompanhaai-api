package com.acompanhaai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class MarketDtos {

    private MarketDtos() {
    }

    public record CreateSupermarketRequest(
            @NotBlank(message = "Informe o nome do supermercado.") @Size(max = 80) String name) {
    }

    public record SupermarketResponse(UUID id, String name) {
    }

    public record ProductResponse(
            UUID id,
            String barcode,
            String name,
            String brand,
            String imageUrl,
            String packageSize,
            String source) {
    }
}
