package com.acompanhaai.catalog;

import com.acompanhaai.config.AppProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class OpenFoodFactsCatalog {

    private static final Logger log = LoggerFactory.getLogger(OpenFoodFactsCatalog.class);

    private final RestClient client;
    private final JsonMapper jsonMapper;
    private final ExternalCatalogGuard guard;

    public OpenFoodFactsCatalog(RestClient.Builder builder, AppProperties properties, JsonMapper jsonMapper, ExternalCatalogGuard guard) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(6));
        this.client = builder
                .baseUrl(properties.openFoodFacts().baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.USER_AGENT, properties.openFoodFacts().userAgent())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.jsonMapper = jsonMapper;
        this.guard = guard;
    }

    public Optional<CatalogProduct> find(String barcode) {
        if (!guard.allow()) {
            return Optional.empty();
        }
        try {
            String body = client.get()
                    .uri("/api/v2/product/{barcode}.json", barcode)
                    .retrieve()
                    .body(String.class);
            if (body == null || body.isBlank()) {
                return Optional.empty();
            }
            JsonNode root = jsonMapper.readTree(body);
            if (root.path("status").asInt(0) != 1) {
                return Optional.empty();
            }
            JsonNode product = root.path("product");
            String name = firstText(product, "product_name_pt", "product_name", "product_name_en", "generic_name");
            if (name == null) {
                return Optional.empty();
            }
            Optional<CatalogProduct> found = Optional.of(new CatalogProduct(
                    barcode,
                    clip(name, 180),
                    clip(firstText(product, "brands"), 120),
                    clip(firstText(product, "image_front_small_url", "image_front_url", "image_url"), 500),
                    clip(firstText(product, "quantity"), 80),
                    ProductSource.OPEN_FOOD_FACTS));
            guard.success();
            return found;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().is5xxServerError()) {
                guard.failure();
                log.warn("Consulta externa indisponível");
            }
            return Optional.empty();
        } catch (RuntimeException ex) {
            guard.failure();
            log.warn("Consulta externa indisponível");
            return Optional.empty();
        }
    }

    private static String firstText(JsonNode node, String... names) {
        for (String name : names) {
            String value = node.path(name).asString("").trim();
            if (!value.isEmpty() && !"null".equalsIgnoreCase(value)) {
                return value;
            }
        }
        return null;
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
