package com.acompanhaai.planning;

import com.acompanhaai.dto.ShoppingListDtos.AddShoppingListItemRequest;
import com.acompanhaai.dto.ShoppingListDtos.CreateShoppingListRequest;
import com.acompanhaai.dto.ShoppingListDtos.ShoppingListResponse;
import com.acompanhaai.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shopping-lists")
public class ShoppingListController {

    private final ShoppingListService shoppingLists;

    public ShoppingListController(ShoppingListService shoppingLists) {
        this.shoppingLists = shoppingLists;
    }

    @GetMapping
    public List<ShoppingListResponse> list() {
        return shoppingLists.list(CurrentUser.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ShoppingListResponse create(@Valid @RequestBody CreateShoppingListRequest request) {
        return shoppingLists.create(CurrentUser.id(), request.name());
    }

    @PatchMapping("/{listId}")
    public ShoppingListResponse rename(@PathVariable UUID listId, @Valid @RequestBody CreateShoppingListRequest request) {
        return shoppingLists.rename(CurrentUser.id(), listId, request.name());
    }

    @PostMapping("/{listId}/items")
    public ShoppingListResponse addItem(@PathVariable UUID listId, @Valid @RequestBody AddShoppingListItemRequest request) {
        return shoppingLists.addItem(CurrentUser.id(), listId, request.name());
    }

    @DeleteMapping("/{listId}/items/{itemId}")
    public ShoppingListResponse removeItem(@PathVariable UUID listId, @PathVariable UUID itemId) {
        return shoppingLists.removeItem(CurrentUser.id(), listId, itemId);
    }

    @DeleteMapping("/{listId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID listId) {
        shoppingLists.delete(CurrentUser.id(), listId);
    }
}
