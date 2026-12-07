package com.acompanhaai.catalog;

import com.acompanhaai.dto.MarketDtos.ProductResponse;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProductService {

    private static final Pattern BARCODE = Pattern.compile("^[0-9A-Za-z]{8,32}$");

    private final ProductRepository products;
    private final BarcodeCatalog catalog;

    public ProductService(ProductRepository products, BarcodeCatalog catalog) {
        this.products = products;
        this.catalog = catalog;
    }

    @Transactional
    public ProductResponse lookup(String barcode) {
        String code = normalize(barcode);
        Product product = products.findByBarcode(code)
                .orElseGet(() -> catalog.find(code)
                        .map(this::saveCatalogProduct)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Produto não encontrado. Confira o nome na gôndola e informe manualmente.")));
        return toResponse(product);
    }

    @Transactional
    public Product resolveForItem(String barcode, String confirmedName, String confirmedBrand) {
        String code = normalize(barcode);
        Product product = products.findByBarcode(code).orElse(null);
        if (product == null) {
            product = catalog.find(code).map(this::saveCatalogProduct).orElse(null);
        }
        if (product == null) {
            if (confirmedName == null || confirmedName.isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Não achamos esse código. Informe o nome do produto para continuar.");
            }
            product = new Product();
            product.setBarcode(code);
            product.setName(clip(confirmedName.trim(), 180));
            product.setBrand(blankToNull(confirmedBrand));
            product.setSource(ProductSource.MANUAL);
            return products.save(product);
        }
        if (confirmedName != null && !confirmedName.isBlank()) {
            product.setName(clip(confirmedName.trim(), 180));
        }
        if (confirmedBrand != null && !confirmedBrand.isBlank()) {
            product.setBrand(clip(confirmedBrand.trim(), 120));
        }
        return products.save(product);
    }

    private Product saveCatalogProduct(CatalogProduct hit) {
        Product product = new Product();
        product.setBarcode(hit.barcode());
        product.setName(hit.name());
        product.setBrand(hit.brand());
        product.setImageUrl(hit.imageUrl());
        product.setPackageSize(hit.packageSize());
        product.setSource(hit.source());
        return products.save(product);
    }

    private static ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getBarcode(),
                product.getName(),
                product.getBrand(),
                product.getImageUrl(),
                product.getPackageSize(),
                product.getSource().name());
    }

    private static String normalize(String barcode) {
        String code = barcode == null ? "" : barcode.trim();
        if (!BARCODE.matcher(code).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um código de barras válido.");
        }
        return code;
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return clip(value.trim(), 120);
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
