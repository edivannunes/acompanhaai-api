package com.acompanhaai.catalog;

public record CatalogProduct(
        String barcode,
        String name,
        String brand,
        String imageUrl,
        String packageSize,
        ProductSource source) {
}
