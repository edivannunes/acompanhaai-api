package com.acompanhaai.purchase;

import com.acompanhaai.dto.PurchaseDtos.AddItemRequest;
import com.acompanhaai.dto.PurchaseDtos.ComparisonResponse;
import com.acompanhaai.dto.PurchaseDtos.CreatePurchaseRequest;
import com.acompanhaai.dto.PurchaseDtos.PurchaseResponse;
import com.acompanhaai.dto.PurchaseDtos.UpdateItemRequest;
import com.acompanhaai.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/purchases")
public class PurchaseController {

    private final PurchaseService purchaseService;

    public PurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseResponse start(@Valid @RequestBody CreatePurchaseRequest request) {
        return purchaseService.start(CurrentUser.id(), request.supermarketId(), request.budget(), request.shoppingListId());
    }

    @GetMapping
    public List<PurchaseResponse> list(@RequestParam(required = false) PurchaseStatus status) {
        return purchaseService.list(CurrentUser.id(), status);
    }

    @GetMapping("/current")
    public ResponseEntity<PurchaseResponse> current() {
        PurchaseResponse purchase = purchaseService.current(CurrentUser.id());
        return purchase == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(purchase);
    }

    @GetMapping("/compare")
    public ComparisonResponse compare(@RequestParam UUID leftId, @RequestParam UUID rightId) {
        return purchaseService.compare(CurrentUser.id(), leftId, rightId);
    }

    @GetMapping("/{purchaseId}")
    public PurchaseResponse get(@PathVariable UUID purchaseId) {
        return purchaseService.get(CurrentUser.id(), purchaseId);
    }

    @PostMapping("/{purchaseId}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseResponse addItem(@PathVariable UUID purchaseId, @Valid @RequestBody AddItemRequest request) {
        return purchaseService.addItem(CurrentUser.id(), purchaseId, request);
    }

    @PatchMapping("/{purchaseId}/items/{itemId}")
    public PurchaseResponse updateItem(
            @PathVariable UUID purchaseId,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateItemRequest request) {
        return purchaseService.updateItem(CurrentUser.id(), purchaseId, itemId, request);
    }

    @DeleteMapping("/{purchaseId}/items/{itemId}")
    public PurchaseResponse removeItem(@PathVariable UUID purchaseId, @PathVariable UUID itemId) {
        return purchaseService.removeItem(CurrentUser.id(), purchaseId, itemId);
    }

    @PostMapping("/{purchaseId}/finish")
    public PurchaseResponse finish(@PathVariable UUID purchaseId) {
        return purchaseService.finish(CurrentUser.id(), purchaseId);
    }

    @DeleteMapping("/{purchaseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID purchaseId) {
        purchaseService.delete(CurrentUser.id(), purchaseId);
    }
}
