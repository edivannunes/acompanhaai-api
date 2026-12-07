package com.acompanhaai.planning;

import com.acompanhaai.dto.ShoppingListDtos.ShoppingListItemResponse;
import com.acompanhaai.dto.ShoppingListDtos.ShoppingListResponse;
import com.acompanhaai.purchase.PurchaseRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ShoppingListService {

    private static final int MAX_ITEMS = 40;

    private final ShoppingListRepository lists;
    private final PurchaseRepository purchases;

    public ShoppingListService(ShoppingListRepository lists, PurchaseRepository purchases) {
        this.lists = lists;
        this.purchases = purchases;
    }

    @Transactional(readOnly = true)
    public List<ShoppingListResponse> list(UUID userId) {
        return lists.findByUserIdOrderByCreatedAtDesc(userId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public ShoppingListResponse create(UUID userId, String name) {
        ShoppingList list = new ShoppingList();
        list.setUserId(userId);
        list.setName(name.trim());
        list.setCreatedAt(Instant.now());
        return toResponse(lists.save(list));
    }

    @Transactional
    public ShoppingListResponse rename(UUID userId, UUID listId, String name) {
        ShoppingList list = require(userId, listId);
        list.setName(name.trim());
        return toResponse(lists.save(list));
    }

    @Transactional
    public ShoppingListResponse addItem(UUID userId, UUID listId, String name) {
        ShoppingList list = require(userId, listId);
        if (list.getItems().size() >= MAX_ITEMS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A lista já tem 40 produtos.");
        }
        ShoppingListItem item = new ShoppingListItem();
        item.setList(list);
        item.setName(name.trim());
        item.setPosition(list.getItems().size());
        list.getItems().add(item);
        return toResponse(lists.save(list));
    }

    @Transactional
    public ShoppingListResponse removeItem(UUID userId, UUID listId, UUID itemId) {
        ShoppingList list = require(userId, listId);
        boolean removed = list.getItems().removeIf(item -> itemId.equals(item.getId()));
        if (!removed) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Produto não encontrado na lista.");
        }
        return toResponse(lists.save(list));
    }

    @Transactional
    public void delete(UUID userId, UUID listId) {
        ShoppingList list = require(userId, listId);
        purchases.detachShoppingList(userId, listId);
        lists.deleteById(list.getId());
    }

    private ShoppingList require(UUID userId, UUID listId) {
        return lists.findByIdAndUserId(listId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lista não encontrada."));
    }

    private ShoppingListResponse toResponse(ShoppingList list) {
        List<ShoppingListItemResponse> items = list.getItems().stream()
                .map(item -> new ShoppingListItemResponse(item.getId(), item.getName()))
                .toList();
        return new ShoppingListResponse(list.getId(), list.getName(), list.getCreatedAt(), items);
    }
}
