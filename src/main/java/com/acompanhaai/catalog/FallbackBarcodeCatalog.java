package com.acompanhaai.catalog;

import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class FallbackBarcodeCatalog implements BarcodeCatalog {

    private final OpenFoodFactsCatalog openFoodFacts;
    private final CadastroProdutoCatalog cadastroProduto;

    public FallbackBarcodeCatalog(OpenFoodFactsCatalog openFoodFacts, CadastroProdutoCatalog cadastroProduto) {
        this.openFoodFacts = openFoodFacts;
        this.cadastroProduto = cadastroProduto;
    }

    @Override
    public Optional<CatalogProduct> find(String barcode) {
        Optional<CatalogProduct> found = openFoodFacts.find(barcode);
        if (found.isPresent()) {
            return found;
        }
        return cadastroProduto.find(barcode);
    }
}
