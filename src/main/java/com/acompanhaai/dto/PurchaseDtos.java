package com.acompanhaai.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PurchaseDtos {

    private PurchaseDtos() {
    }

    public record CreatePurchaseRequest(
            @NotNull(message = "Escolha o supermercado.") UUID supermarketId,
            @DecimalMin(value = "0.01", message = "O orçamento precisa ser maior que zero.")
            @DecimalMax("99999.99") @Digits(integer = 5, fraction = 2) BigDecimal budget,
            UUID shoppingListId) {
    }

    public record AddItemRequest(
            @NotBlank @Pattern(regexp = "^[0-9A-Za-z]{4,32}$", message = "Informe um código de barras válido.") String barcode,
            @NotNull @DecimalMin(value = "0.01", message = "O preço da gôndola precisa ser maior que zero.")
            @DecimalMax("99999.99") @Digits(integer = 5, fraction = 2) BigDecimal unitPrice,
            @NotNull @Min(value = 1, message = "Informe pelo menos uma unidade.") @Max(999) Integer quantity,
            @Size(max = 180) String name,
            @Size(max = 120) String brand,
            @Size(max = 20) String offerKind,
            @Min(2) @Max(99) Integer offerTake,
            @Min(1) @Max(98) Integer offerPay,
            @Min(1) @Max(99) Integer offerPercent,
            @Min(2) @Max(999) Integer offerFromQuantity,
            @DecimalMin("0.01") @DecimalMax("99999.99") @Digits(integer = 5, fraction = 2) BigDecimal offerFromPrice) {
    }

    public record UpdateItemRequest(
            @NotNull @DecimalMin("0.01") @DecimalMax("99999.99") @Digits(integer = 5, fraction = 2) BigDecimal unitPrice,
            @NotNull @Min(1) @Max(999) Integer quantity,
            @Size(max = 180) String name,
            @Size(max = 120) String brand,
            @Size(max = 20) String offerKind,
            @Min(2) @Max(99) Integer offerTake,
            @Min(1) @Max(98) Integer offerPay,
            @Min(1) @Max(99) Integer offerPercent,
            @Min(2) @Max(999) Integer offerFromQuantity,
            @DecimalMin("0.01") @DecimalMax("99999.99") @Digits(integer = 5, fraction = 2) BigDecimal offerFromPrice) {
    }

    public record ItemResponse(
            UUID id,
            String barcode,
            String productName,
            String brand,
            String imageUrl,
            String packageSize,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal,
            String offerKind,
            String offerLabel,
            Integer offerTake,
            Integer offerPay,
            Integer offerPercent,
            Integer offerFromQuantity,
            BigDecimal offerFromPrice,
            boolean priceRise,
            BigDecimal previousUnitPrice,
            int risePercent) {
    }

    public record LastPriceResponse(BigDecimal unitPrice, Instant boughtAt) {
    }

    public record PlanItemResponse(UUID id, String name, boolean bought) {
    }

    public record PurchaseResponse(
            UUID id,
            String status,
            UUID supermarketId,
            String supermarketName,
            Instant startedAt,
            Instant finishedAt,
            BigDecimal budget,
            BigDecimal total,
            int itemCount,
            List<ItemResponse> items,
            UUID shoppingListId,
            String shoppingListName,
            List<PlanItemResponse> plan) {
    }

    public record PurchaseSide(UUID id, String supermarketName, Instant startedAt, BigDecimal total, int itemCount) {
    }

    public record ComparisonLine(
            String barcode,
            String name,
            BigDecimal leftUnitPrice,
            Integer leftQuantity,
            BigDecimal rightUnitPrice,
            Integer rightQuantity,
            BigDecimal unitPriceDifference) {
    }

    public record ComparisonResponse(
            PurchaseSide left,
            PurchaseSide right,
            BigDecimal totalDifference,
            List<ComparisonLine> lines) {
    }

    public record HabitSummary(
            String barcode,
            String name,
            String brand,
            String imageUrl,
            String packageSize,
            int timesBought,
            BigDecimal bestUnitPrice,
            String bestSupermarketName,
            Instant bestBoughtAt,
            Instant comparedSince,
            boolean threeMonthLimit) {
    }

    public record HabitPurchase(
            UUID purchaseId,
            String supermarketName,
            Instant boughtAt,
            BigDecimal unitPrice,
            int quantity,
            boolean bestPrice) {
    }

    public record HabitDetail(
            String barcode,
            String name,
            String brand,
            String imageUrl,
            String packageSize,
            int timesBought,
            BigDecimal bestUnitPrice,
            Instant comparedSince,
            boolean threeMonthLimit,
            List<HabitPurchase> purchases) {
    }
}
