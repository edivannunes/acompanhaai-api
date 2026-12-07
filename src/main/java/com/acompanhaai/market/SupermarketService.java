package com.acompanhaai.market;

import com.acompanhaai.dto.MarketDtos.CreateSupermarketRequest;
import com.acompanhaai.dto.MarketDtos.SupermarketResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupermarketService {

    private final SupermarketRepository supermarkets;

    public SupermarketService(SupermarketRepository supermarkets) {
        this.supermarkets = supermarkets;
    }

    @Transactional(readOnly = true)
    public List<SupermarketResponse> list(UUID userId) {
        return supermarkets.findByUserIdOrderByNameAsc(userId).stream()
                .map(market -> new SupermarketResponse(market.getId(), market.getName()))
                .toList();
    }

    @Transactional
    public SupermarketResponse create(UUID userId, CreateSupermarketRequest request) {
        String name = request.name().trim().replaceAll("\\s+", " ");
        if (supermarkets.existsByUserIdAndNameIgnoreCase(userId, name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Você já cadastrou esse supermercado.");
        }
        Supermarket market = new Supermarket();
        market.setUserId(userId);
        market.setName(name);
        supermarkets.save(market);
        return new SupermarketResponse(market.getId(), market.getName());
    }

    @Transactional(readOnly = true)
    public Supermarket requireOwned(UUID userId, UUID supermarketId) {
        return supermarkets.findByIdAndUserId(supermarketId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Supermercado não encontrado."));
    }
}
