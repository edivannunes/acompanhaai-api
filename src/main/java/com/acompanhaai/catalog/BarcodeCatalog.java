package com.acompanhaai.catalog;

import java.util.Optional;

public interface BarcodeCatalog {

    Optional<CatalogProduct> find(String barcode);
}
