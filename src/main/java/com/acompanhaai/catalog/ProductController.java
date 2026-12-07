package com.acompanhaai.catalog;

import com.acompanhaai.dto.MarketDtos.ProductResponse;
import com.acompanhaai.dto.PurchaseDtos.HabitDetail;
import com.acompanhaai.dto.PurchaseDtos.HabitSummary;
import com.acompanhaai.dto.PurchaseDtos.LastPriceResponse;
import com.acompanhaai.purchase.PurchaseService;
import com.acompanhaai.security.CurrentUser;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;
    private final PurchaseService purchaseService;

    public ProductController(ProductService productService, PurchaseService purchaseService) {
        this.productService = productService;
        this.purchaseService = purchaseService;
    }

    @GetMapping("/barcode/{barcode}")
    public ProductResponse byBarcode(@PathVariable String barcode) {
        CurrentUser.id();
        return productService.lookup(barcode);
    }

    @GetMapping("/barcode/{barcode}/last-price")
    public LastPriceResponse lastPrice(@PathVariable String barcode) {
        return purchaseService.lastShelfPrice(CurrentUser.id(), barcode);
    }

    @GetMapping("/known")
    public List<String> known() {
        return purchaseService.knownProductNames(CurrentUser.id());
    }

    @GetMapping("/habits")
    public List<HabitSummary> habits() {
        return purchaseService.habits(CurrentUser.id());
    }

    @GetMapping("/habits/{barcode}")
    public HabitDetail habit(@PathVariable String barcode) {
        return purchaseService.habit(CurrentUser.id(), barcode);
    }
}
