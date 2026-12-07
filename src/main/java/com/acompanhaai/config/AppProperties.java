package com.acompanhaai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, OpenFoodFacts openFoodFacts, CadastroProduto cadastroProduto) {

    public record Jwt(String secret, int expirationMinutes, int refreshDays) {
    }

    public record OpenFoodFacts(String baseUrl, String userAgent) {
    }

    public record CadastroProduto(String baseUrl, String userAgent) {
    }
}
