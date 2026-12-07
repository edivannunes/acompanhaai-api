package com.acompanhaai.market;

import com.acompanhaai.dto.MarketDtos.CreateSupermarketRequest;
import com.acompanhaai.dto.MarketDtos.SupermarketResponse;
import com.acompanhaai.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/supermarkets")
public class SupermarketController {

    private final SupermarketService supermarketService;

    public SupermarketController(SupermarketService supermarketService) {
        this.supermarketService = supermarketService;
    }

    @GetMapping
    public List<SupermarketResponse> list() {
        return supermarketService.list(CurrentUser.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupermarketResponse create(@Valid @RequestBody CreateSupermarketRequest request) {
        return supermarketService.create(CurrentUser.id(), request);
    }
}
