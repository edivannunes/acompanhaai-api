package com.acompanhaai.catalog;

import com.acompanhaai.config.AppProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class CadastroProdutoCatalog {

    private static final Logger log = LoggerFactory.getLogger(CadastroProdutoCatalog.class);
    private static final Pattern DESCRIPTION = row("Descrição");
    private static final Pattern BRAND = row("Marca");

    private final RestClient client;
    private final ExternalCatalogGuard guard;

    public CadastroProdutoCatalog(RestClient.Builder builder, AppProperties properties, ExternalCatalogGuard guard) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(6));
        this.client = builder
                .baseUrl(properties.cadastroProduto().baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.USER_AGENT, properties.cadastroProduto().userAgent())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)
                .build();
        this.guard = guard;
    }

    public Optional<CatalogProduct> find(String barcode) {
        if (!guard.allow()) {
            return Optional.empty();
        }
        try {
            String body = client.get()
                    .uri("/produto/{barcode}/", barcode)
                    .retrieve()
                    .body(String.class);
            Optional<CatalogProduct> found = read(barcode, body);
            if (found.isPresent()) {
                guard.success();
            }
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

    static Optional<CatalogProduct> read(String barcode, String body) {
        if (body == null || body.isBlank()) {
            return Optional.empty();
        }
        String name = cell(body, DESCRIPTION);
        if (name == null) {
            return Optional.empty();
        }
        return Optional.of(new CatalogProduct(
                barcode,
                clip(name, 180),
                clip(cell(body, BRAND), 120),
                null,
                null,
                ProductSource.CADASTRO_PRODUTO));
    }

    private static Pattern row(String label) {
        return Pattern.compile("<tr>\\s*<th>\\s*" + label + "\\s*</th>\\s*<td>(.*?)</td>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    }

    private static String cell(String html, Pattern pattern) {
        Matcher matcher = pattern.matcher(html);
        if (!matcher.find()) {
            return null;
        }
        String text = matcher.group(1).replaceAll("<[^>]+>", " ");
        text = text.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
        text = text.replaceAll("\\s+", " ").trim();
        return text.isEmpty() ? null : text;
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
