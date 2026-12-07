package com.acompanhaai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.acompanhaai.catalog.BarcodeCatalog;
import com.acompanhaai.purchase.PurchaseRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@MockitoBean(types = BarcodeCatalog.class)
class PurchaseFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private PurchaseRepository purchaseRepository;

    @Test
    void acompanhaCompraSalvaHistoricoECompara() throws Exception {
        mockMvc.perform(get("/api/purchases/current")).andExpect(status().isUnauthorized());

        String token = register();
        String market = createSupermarket(token, "Mercado Centro");
        String purchaseId = startPurchase(token, market, "300.00");

        mockMvc.perform(get("/api/products/barcode/7900000000001").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound());

        JsonNode cart = addItem(token, purchaseId, "7891000100103", "5.00", 2, "Leite");
        assertThat(cart.get("total").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(cart.get("budget").decimalValue()).isEqualByComparingTo("300.00");
        String milkId = cart.get("items").get(0).get("id").asString();

        cart = json(mockMvc.perform(patch("/api/purchases/" + purchaseId + "/items/" + milkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitPrice\":4.50,\"quantity\":2}"))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(cart.get("total").decimalValue()).isEqualByComparingTo("9.00");

        cart = addItem(token, purchaseId, "7891000100103", "4.50", 1, "Leite");
        assertThat(cart.get("items").get(0).get("quantity").asInt()).isEqualTo(3);
        assertThat(cart.get("total").decimalValue()).isEqualByComparingTo("13.50");

        addItem(token, purchaseId, "7892000200204", "8.00", 1, "Pão");
        JsonNode finished = json(mockMvc.perform(post("/api/purchases/" + purchaseId + "/finish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(finished.get("status").asString()).isEqualTo("FINISHED");
        assertThat(finished.get("total").decimalValue()).isEqualByComparingTo("21.50");

        String secondMarket = createSupermarket(token, "Mercado Bairro");
        String secondId = startPurchase(token, secondMarket);
        addItem(token, secondId, "7891000100103", "6.00", 1, "Leite");
        addItem(token, secondId, "7893000300305", "4.50", 2, "Arroz");
        mockMvc.perform(post("/api/purchases/" + secondId + "/finish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        JsonNode comparison = json(mockMvc.perform(get("/api/purchases/compare")
                        .param("leftId", purchaseId)
                        .param("rightId", secondId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(comparison.get("left").get("total").decimalValue()).isEqualByComparingTo("21.50");
        assertThat(comparison.get("right").get("total").decimalValue()).isEqualByComparingTo("15.00");
        assertThat(comparison.get("totalDifference").decimalValue()).isEqualByComparingTo("-6.50");

        JsonNode milk = line(comparison, "7891000100103");
        assertThat(milk.get("leftUnitPrice").decimalValue()).isEqualByComparingTo("4.50");
        assertThat(milk.get("leftQuantity").asInt()).isEqualTo(3);
        assertThat(milk.get("rightUnitPrice").decimalValue()).isEqualByComparingTo("6.00");
        assertThat(milk.get("unitPriceDifference").decimalValue()).isEqualByComparingTo("1.50");
        assertThat(line(comparison, "7892000200204").get("rightUnitPrice").isNull()).isTrue();
        assertThat(line(comparison, "7893000300305").get("leftUnitPrice").isNull()).isTrue();

        mockMvc.perform(delete("/api/purchases/" + purchaseId).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());
    }

    @Test
    void mostraMelhorPrecoDosUltimosTresMesesEOndeFoiComprado() throws Exception {
        JsonNode auth = json(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Bia","email":"bia@example.com","password":"123456"}
                                """))
                .andExpect(status().isCreated())
                .andReturn());
        String token = auth.get("token").asString();

        String oldMarket = createSupermarket(token, "Mercado Antigo");
        String oldId = startPurchase(token, oldMarket);
        addItem(token, oldId, "7891000100103", "3.00", 1, "Leite");
        addItem(token, oldId, "7894000400406", "2.00", 1, "Sabão");
        mockMvc.perform(post("/api/purchases/" + oldId + "/finish").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        var old = purchaseRepository.findById(UUID.fromString(oldId)).orElseThrow();
        old.setFinishedAt(Instant.now().minus(100, ChronoUnit.DAYS));
        purchaseRepository.save(old);

        String center = createSupermarket(token, "Mercado Centro");
        String centerId = startPurchase(token, center);
        addItem(token, centerId, "7891000100103", "4.50", 2, "Leite");
        addItem(token, centerId, "7892000200204", "8.00", 1, "Pão");
        mockMvc.perform(post("/api/purchases/" + centerId + "/finish").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        String neighborhood = createSupermarket(token, "Mercado Bairro");
        String neighborhoodId = startPurchase(token, neighborhood);
        addItem(token, neighborhoodId, "7891000100103", "6.00", 1, "Leite");
        mockMvc.perform(post("/api/purchases/" + neighborhoodId + "/finish").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        String openMarket = createSupermarket(token, "Mercado Aberto");
        String openId = startPurchase(token, openMarket);
        addItem(token, openId, "7891000100103", "1.00", 1, "Leite");

        JsonNode habits = json(mockMvc.perform(get("/api/products/habits").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(habits.size()).isEqualTo(2);
        assertThat(habits.get(0).get("barcode").asString()).isEqualTo("7891000100103");
        assertThat(habits.get(0).get("timesBought").asInt()).isEqualTo(2);
        assertThat(habits.get(0).get("bestUnitPrice").decimalValue()).isEqualByComparingTo("4.50");
        assertThat(habits.get(0).get("bestSupermarketName").asString()).isEqualTo("Mercado Centro");
        assertThat(habits.get(0).get("threeMonthLimit").asBoolean()).isTrue();
        assertThat(habits.get(1).get("name").asString()).isEqualTo("Pão");
        assertThat(habits.get(1).get("threeMonthLimit").asBoolean()).isFalse();
        boolean soapListed = false;
        for (JsonNode habit : habits) {
            if ("7894000400406".equals(habit.get("barcode").asString())) {
                soapListed = true;
            }
        }
        assertThat(soapListed).isFalse();

        JsonNode milk = json(mockMvc.perform(get("/api/products/habits/7891000100103")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(milk.get("purchases").size()).isEqualTo(2);
        assertThat(milk.get("purchases").get(0).get("supermarketName").asString()).isEqualTo("Mercado Bairro");
        assertThat(milk.get("purchases").get(0).get("bestPrice").asBoolean()).isFalse();
        assertThat(milk.get("purchases").get(1).get("supermarketName").asString()).isEqualTo("Mercado Centro");
        assertThat(milk.get("purchases").get(1).get("bestPrice").asBoolean()).isTrue();
        assertThat(milk.get("purchases").get(1).get("unitPrice").decimalValue()).isEqualByComparingTo("4.50");
        assertThat(milk.get("threeMonthLimit").asBoolean()).isTrue();
        for (JsonNode place : milk.get("purchases")) {
            assertThat(place.get("supermarketName").asString()).isNotEqualTo("Mercado Antigo");
        }
    }

    @Test
    void promocaoDaGondolaEntraNoTotalDaLinha() throws Exception {
        JsonNode auth = json(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Caio","email":"caio@example.com","password":"123456"}
                                """))
                .andExpect(status().isCreated())
                .andReturn());
        String token = auth.get("token").asString();
        String market = createSupermarket(token, "Mercado Oferta");
        String purchaseId = startPurchase(token, market);

        JsonNode takePay = addOffer(token, purchaseId, "7891000100103", "5.00", 4, "Iogurte", """
                ,"offerKind":"TAKE_PAY","offerTake":3,"offerPay":2
                """);
        assertThat(takePay.get("items").get(0).get("lineTotal").decimalValue()).isEqualByComparingTo("15.00");
        assertThat(takePay.get("items").get(0).get("offerLabel").asString()).isEqualTo("Leve 3 pague 2");
        assertThat(takePay.get("total").decimalValue()).isEqualByComparingTo("15.00");

        JsonNode second = addOffer(token, purchaseId, "7892000200204", "10.00", 3, "Suco", """
                ,"offerKind":"SECOND_DISCOUNT","offerPercent":50
                """);
        assertThat(item(second, "7892000200204").get("lineTotal").decimalValue()).isEqualByComparingTo("25.00");

        JsonNode tier = addOffer(token, purchaseId, "7893000300305", "5.00", 2, "Arroz", """
                ,"offerKind":"FROM_QUANTITY","offerFromQuantity":3,"offerFromPrice":4.00
                """);
        JsonNode rice = item(tier, "7893000300305");
        assertThat(rice.get("lineTotal").decimalValue()).isEqualByComparingTo("10.00");
        tier = json(mockMvc.perform(patch("/api/purchases/" + purchaseId + "/items/" + rice.get("id").asString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitPrice\":5.00,\"quantity\":3}"))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(item(tier, "7893000300305").get("lineTotal").decimalValue()).isEqualByComparingTo("12.00");
        assertThat(tier.get("total").decimalValue()).isEqualByComparingTo("52.00");
    }

    @Test
    void etiquetaAcimaDeDezPorCentoEntraMarcadaComoMaisCara() throws Exception {
        JsonNode auth = json(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Davi","email":"davi@example.com","password":"123456"}
                                """))
                .andExpect(status().isCreated())
                .andReturn());
        String token = auth.get("token").asString();
        String market = createSupermarket(token, "Mercado Alta");
        String firstId = startPurchase(token, market);
        addItem(token, firstId, "7894000400406", "2.00", 1, "Café");
        mockMvc.perform(post("/api/purchases/" + firstId + "/finish").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        String secondId = startPurchase(token, market);
        JsonNode within = addItem(token, secondId, "7894000400406", "2.20", 1, "Café");
        assertThat(item(within, "7894000400406").get("priceRise").asBoolean()).isFalse();
        mockMvc.perform(post("/api/purchases/" + secondId + "/finish").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        String thirdId = startPurchase(token, market);
        JsonNode above = addItem(token, thirdId, "7894000400406", "2.50", 1, "Café");
        JsonNode coffee = item(above, "7894000400406");
        assertThat(coffee.get("priceRise").asBoolean()).isTrue();
        assertThat(coffee.get("previousUnitPrice").decimalValue()).isEqualByComparingTo("2.20");
        assertThat(coffee.get("risePercent").asInt()).isGreaterThan(10);
    }

    @Test
    void refreshGiraASessaoERevogaOTokenAntigo() throws Exception {
        JsonNode auth = json(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Rota","email":"rota@example.com","password":"123456"}
                                """))
                .andExpect(status().isCreated())
                .andReturn());
        String refresh = auth.get("refreshToken").asString();

        JsonNode rotated = json(mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(get("/api/purchases/current").header(HttpHeaders.AUTHORIZATION, bearer(rotated.get("token").asString())))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + rotated.get("refreshToken").asString() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    private String register() throws Exception {
        JsonNode body = json(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ana","email":"ana@example.com","password":"123456"}
                                """))
                .andExpect(status().isCreated())
                .andReturn());
        return body.get("token").asString();
    }

    private String createSupermarket(String token, String name) throws Exception {
        JsonNode body = json(mockMvc.perform(post("/api/supermarkets")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn());
        return body.get("id").asString();
    }

    private String startPurchase(String token, String supermarketId) throws Exception {
        return startPurchase(token, supermarketId, null);
    }

    private String startPurchase(String token, String supermarketId, String budget) throws Exception {
        String content = budget == null
                ? "{\"supermarketId\":\"" + supermarketId + "\"}"
                : "{\"supermarketId\":\"" + supermarketId + "\",\"budget\":" + budget + "}";
        JsonNode body = json(mockMvc.perform(post("/api/purchases")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(content))
                .andExpect(status().isCreated())
                .andReturn());
        return body.get("id").asString();
    }

    private JsonNode addItem(String token, String purchaseId, String barcode, String price, int quantity, String name)
            throws Exception {
        return json(mockMvc.perform(post("/api/purchases/" + purchaseId + "/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"barcode":"%s","unitPrice":%s,"quantity":%d,"name":"%s"}
                                """.formatted(barcode, price, quantity, name)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private JsonNode addOffer(
            String token, String purchaseId, String barcode, String price, int quantity, String name, String offer)
            throws Exception {
        return json(mockMvc.perform(post("/api/purchases/" + purchaseId + "/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"barcode":"%s","unitPrice":%s,"quantity":%d,"name":"%s"%s}
                                """.formatted(barcode, price, quantity, name, offer)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private static JsonNode item(JsonNode purchase, String barcode) {
        for (JsonNode item : purchase.get("items")) {
            if (barcode.equals(item.get("barcode").asString())) {
                return item;
            }
        }
        throw new AssertionError("Item não encontrado: " + barcode);
    }

    private JsonNode json(MvcResult result) throws Exception {
        return jsonMapper.readTree(result.getResponse().getContentAsString());
    }

    private static JsonNode line(JsonNode comparison, String barcode) {
        for (JsonNode line : comparison.get("lines")) {
            if (barcode.equals(line.get("barcode").asString())) {
                return line;
            }
        }
        throw new AssertionError("Linha não encontrada: " + barcode);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
