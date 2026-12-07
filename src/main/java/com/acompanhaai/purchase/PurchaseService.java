package com.acompanhaai.purchase;

import com.acompanhaai.catalog.Product;
import com.acompanhaai.catalog.ProductService;
import com.acompanhaai.dto.PurchaseDtos.AddItemRequest;
import com.acompanhaai.dto.PurchaseDtos.ComparisonLine;
import com.acompanhaai.dto.PurchaseDtos.ComparisonResponse;
import com.acompanhaai.dto.PurchaseDtos.HabitDetail;
import com.acompanhaai.dto.PurchaseDtos.HabitPurchase;
import com.acompanhaai.dto.PurchaseDtos.HabitSummary;
import com.acompanhaai.dto.PurchaseDtos.ItemResponse;
import com.acompanhaai.dto.PurchaseDtos.LastPriceResponse;
import com.acompanhaai.dto.PurchaseDtos.PlanItemResponse;
import com.acompanhaai.dto.PurchaseDtos.PurchaseResponse;
import com.acompanhaai.dto.PurchaseDtos.PurchaseSide;
import com.acompanhaai.dto.PurchaseDtos.UpdateItemRequest;
import com.acompanhaai.market.Supermarket;
import com.acompanhaai.market.SupermarketService;
import com.acompanhaai.planning.ShoppingList;
import com.acompanhaai.planning.ShoppingListItem;
import com.acompanhaai.planning.ShoppingListRepository;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PurchaseService {

    static final int PRICE_RISE_PERCENT = 10;
    private static final Instant OPEN_PURCHASE_HORIZON = Instant.parse("9999-12-31T00:00:00Z");

    private final PurchaseRepository purchases;
    private final SupermarketService supermarkets;
    private final ProductService products;
    private final ShoppingListRepository shoppingLists;

    public PurchaseService(PurchaseRepository purchases, SupermarketService supermarkets, ProductService products, ShoppingListRepository shoppingLists) {
        this.purchases = purchases;
        this.supermarkets = supermarkets;
        this.products = products;
        this.shoppingLists = shoppingLists;
    }

    @Transactional
    public PurchaseResponse start(UUID userId, UUID supermarketId, BigDecimal budget, UUID shoppingListId) {
        if (purchases.existsByUserIdAndStatus(userId, PurchaseStatus.IN_PROGRESS)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Você já tem uma compra em andamento.");
        }
        Supermarket supermarket = supermarkets.requireOwned(userId, supermarketId);
        Purchase purchase = new Purchase();
        purchase.setUserId(userId);
        purchase.setSupermarket(supermarket);
        purchase.setStatus(PurchaseStatus.IN_PROGRESS);
        purchase.setStartedAt(Instant.now());
        if (budget != null) {
            purchase.setBudget(money(budget));
        }
        if (shoppingListId != null) {
            ShoppingList list = shoppingLists.findByIdAndUserId(shoppingListId, userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lista não encontrada."));
            purchase.setShoppingList(list);
        }
        return toResponse(purchases.save(purchase));
    }

    @Transactional(readOnly = true)
    public List<PurchaseResponse> list(UUID userId, PurchaseStatus status) {
        List<Purchase> found = status == null
                ? purchases.findByUserIdOrderByStartedAtDesc(userId)
                : purchases.findByUserIdAndStatusOrderByStartedAtDesc(userId, status);
        return found.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PurchaseResponse current(UUID userId) {
        return purchases.findFirstByUserIdAndStatusOrderByStartedAtDesc(userId, PurchaseStatus.IN_PROGRESS)
                .map(this::toResponse)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public PurchaseResponse get(UUID userId, UUID purchaseId) {
        return toResponse(requireOwned(userId, purchaseId));
    }

    @Transactional
    public PurchaseResponse addItem(UUID userId, UUID purchaseId, AddItemRequest request) {
        Purchase purchase = requireOpen(userId, purchaseId);
        Product product = products.resolveForItem(request.barcode(), request.name(), request.brand());
        BigDecimal unitPrice = money(request.unitPrice());
        OfferKind offer = offerKind(request.offerKind());
        OfferTerms terms = offerTerms(offer, unitPrice, request.offerTake(), request.offerPay(), request.offerPercent(), request.offerFromQuantity(), request.offerFromPrice());
        purchase.getItems().stream()
                .filter(item -> item.getProduct().getBarcode().equals(product.getBarcode()))
                .filter(item -> item.getUnitPrice().compareTo(unitPrice) == 0)
                .filter(item -> item.sameOffer(offer, terms.take(), terms.pay(), terms.percent(), terms.fromQuantity(), terms.fromPrice()))
                .findFirst()
                .ifPresentOrElse(item -> {
                    item.setQuantity(Math.min(999, item.getQuantity() + request.quantity()));
                    item.recalculate();
                }, () -> {
                    PurchaseItem item = new PurchaseItem();
                    item.setPurchase(purchase);
                    item.setProduct(product);
                    item.setUnitPrice(unitPrice);
                    item.setQuantity(request.quantity());
                    item.setOfferKind(offer);
                    item.setOfferTake(terms.take());
                    item.setOfferPay(terms.pay());
                    item.setOfferPercent(terms.percent());
                    item.setOfferFromQuantity(terms.fromQuantity());
                    item.setOfferFromPrice(terms.fromPrice());
                    item.recalculate();
                    purchase.getItems().add(item);
                });
        return toResponse(purchases.save(purchase));
    }

    @Transactional
    public PurchaseResponse updateItem(UUID userId, UUID purchaseId, UUID itemId, UpdateItemRequest request) {
        Purchase purchase = requireOpen(userId, purchaseId);
        PurchaseItem item = findItem(purchase, itemId);
        item.setUnitPrice(money(request.unitPrice()));
        item.setQuantity(request.quantity());
        if (request.name() != null && !request.name().isBlank()) {
            item.getProduct().setName(request.name().trim());
        }
        if (request.brand() != null) {
            String brand = request.brand().trim();
            item.getProduct().setBrand(brand.isEmpty() ? null : brand);
        }
        if (request.offerKind() != null) {
            OfferKind offer = offerKind(request.offerKind());
            OfferTerms terms = offerTerms(offer, item.getUnitPrice(), request.offerTake(), request.offerPay(), request.offerPercent(), request.offerFromQuantity(), request.offerFromPrice());
            item.setOfferKind(offer);
            item.setOfferTake(terms.take());
            item.setOfferPay(terms.pay());
            item.setOfferPercent(terms.percent());
            item.setOfferFromQuantity(terms.fromQuantity());
            item.setOfferFromPrice(terms.fromPrice());
        }
        item.recalculate();
        return toResponse(purchases.save(purchase));
    }

    @Transactional
    public PurchaseResponse removeItem(UUID userId, UUID purchaseId, UUID itemId) {
        Purchase purchase = requireOpen(userId, purchaseId);
        boolean removed = purchase.getItems().removeIf(item -> itemId.equals(item.getId()));
        if (!removed) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Item não encontrado.");
        }
        return toResponse(purchases.save(purchase));
    }

    @Transactional
    public PurchaseResponse finish(UUID userId, UUID purchaseId) {
        Purchase purchase = requireOpen(userId, purchaseId);
        if (purchase.getItems().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Adicione ao menos um produto antes de salvar.");
        }
        purchase.setStatus(PurchaseStatus.FINISHED);
        purchase.setFinishedAt(Instant.now());
        return toResponse(purchases.save(purchase));
    }

    @Transactional
    public void delete(UUID userId, UUID purchaseId) {
        purchases.delete(requireOwned(userId, purchaseId));
    }

    @Transactional(readOnly = true)
    public ComparisonResponse compare(UUID userId, UUID leftId, UUID rightId) {
        if (leftId.equals(rightId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escolha duas compras diferentes.");
        }
        Purchase left = requireFinished(userId, leftId);
        Purchase right = requireFinished(userId, rightId);
        Map<String, Aggregate> leftItems = aggregate(left);
        Map<String, Aggregate> rightItems = aggregate(right);
        List<ComparisonLine> lines = new ArrayList<>();
        for (String barcode : union(leftItems, rightItems)) {
            Aggregate leftItem = leftItems.get(barcode);
            Aggregate rightItem = rightItems.get(barcode);
            BigDecimal difference = leftItem != null && rightItem != null
                    ? rightItem.unitPrice().subtract(leftItem.unitPrice())
                    : null;
            String name = leftItem != null ? leftItem.name() : rightItem.name();
            lines.add(new ComparisonLine(
                    barcode,
                    name,
                    leftItem == null ? null : leftItem.unitPrice(),
                    leftItem == null ? null : leftItem.quantity(),
                    rightItem == null ? null : rightItem.unitPrice(),
                    rightItem == null ? null : rightItem.quantity(),
                    difference));
        }
        lines.sort(Comparator
                .comparing((ComparisonLine line) -> line.unitPriceDifference() == null ? 1 : 0)
                .thenComparing(
                        line -> line.unitPriceDifference() == null ? BigDecimal.ZERO : line.unitPriceDifference().abs(),
                        Comparator.reverseOrder())
                .thenComparing(ComparisonLine::name, String.CASE_INSENSITIVE_ORDER));
        return new ComparisonResponse(
                side(left),
                side(right),
                right.total().subtract(left.total()),
                lines);
    }

    @Transactional(readOnly = true)
    public List<String> knownProductNames(UUID userId) {
        Map<String, String> names = new LinkedHashMap<>();
        for (Purchase purchase : purchases.findByUserIdAndStatusOrderByStartedAtDesc(userId, PurchaseStatus.FINISHED)) {
            for (PurchaseItem item : purchase.getItems()) {
                Product product = item.getProduct();
                if (product == null || product.getName() == null || product.getName().isBlank()) {
                    continue;
                }
                names.putIfAbsent(fold(product.getName()), product.getName().trim());
            }
        }
        return names.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    @Transactional(readOnly = true)
    public List<HabitSummary> habits(UUID userId) {
        return habitsByBarcode(userId).values().stream()
                .map(bucket -> new HabitSummary(
                        bucket.product.getBarcode(),
                        bucket.product.getName(),
                        bucket.product.getBrand(),
                        bucket.product.getImageUrl(),
                        bucket.product.getPackageSize(),
                        bucket.timesBought,
                        bucket.bestUnitPrice,
                        bucket.bestSupermarketName,
                        bucket.bestBoughtAt,
                        bucket.comparedSince,
                        bucket.threeMonthLimit))
                .sorted(Comparator
                        .comparingInt(HabitSummary::timesBought).reversed()
                        .thenComparing(HabitSummary::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    public HabitDetail habit(UUID userId, String barcode) {
        Bucket bucket = habitsByBarcode(userId).get(barcode);
        if (bucket == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Esse produto ainda não aparece nas suas compras salvas.");
        }
        List<HabitPurchase> purchases = bucket.purchases.stream()
                .sorted(Comparator.comparing(HabitPurchase::boughtAt).reversed())
                .toList();
        return new HabitDetail(
                bucket.product.getBarcode(),
                bucket.product.getName(),
                bucket.product.getBrand(),
                bucket.product.getImageUrl(),
                bucket.product.getPackageSize(),
                bucket.timesBought,
                bucket.bestUnitPrice,
                bucket.comparedSince,
                bucket.threeMonthLimit,
                purchases);
    }

    private Map<String, Bucket> habitsByBarcode(UUID userId) {
        Instant threeMonthsAgo = Instant.now().atZone(ZoneOffset.UTC).minusMonths(3).toInstant();
        List<Purchase> finished = purchases.findByUserIdAndStatusOrderByStartedAtDesc(userId, PurchaseStatus.FINISHED);
        Map<String, Instant> firstBoughtAt = new LinkedHashMap<>();
        Map<String, Product> productOf = new LinkedHashMap<>();
        for (Purchase purchase : finished) {
            if (purchase.getFinishedAt() == null || purchase.getSupermarket() == null) {
                continue;
            }
            for (PurchaseItem item : purchase.getItems()) {
                Product product = item.getProduct();
                if (product == null || product.getBarcode() == null || item.getUnitPrice() == null) {
                    continue;
                }
                productOf.putIfAbsent(product.getBarcode(), product);
                firstBoughtAt.merge(product.getBarcode(), purchase.getFinishedAt(), (current, next) -> current.isBefore(next) ? current : next);
            }
        }
        Map<String, Bucket> grouped = new LinkedHashMap<>();
        for (Purchase purchase : finished) {
            if (purchase.getFinishedAt() == null || purchase.getSupermarket() == null) {
                continue;
            }
            Map<String, int[]> quantityByBarcode = new LinkedHashMap<>();
            Map<String, BigDecimal> priceByBarcode = new LinkedHashMap<>();
            for (PurchaseItem item : purchase.getItems()) {
                Product product = item.getProduct();
                if (product == null || product.getBarcode() == null || item.getUnitPrice() == null) {
                    continue;
                }
                String barcode = product.getBarcode();
                quantityByBarcode.merge(barcode, new int[] {item.getQuantity()}, (left, right) -> {
                    left[0] += right[0];
                    return left;
                });
                priceByBarcode.merge(barcode, item.getUnitPrice(), BigDecimal::min);
            }
            for (String barcode : priceByBarcode.keySet()) {
                Instant first = firstBoughtAt.get(barcode);
                Instant comparedSince = first.isAfter(threeMonthsAgo) ? first : threeMonthsAgo;
                if (purchase.getFinishedAt().isBefore(comparedSince)) {
                    continue;
                }
                BigDecimal unitPrice = priceByBarcode.get(barcode);
                Bucket bucket = grouped.computeIfAbsent(barcode, ignored -> new Bucket(productOf.get(barcode), comparedSince, !first.isAfter(threeMonthsAgo)));
                bucket.timesBought++;
                boolean best = bucket.bestUnitPrice == null
                        || unitPrice.compareTo(bucket.bestUnitPrice) < 0
                        || (unitPrice.compareTo(bucket.bestUnitPrice) == 0
                                && purchase.getFinishedAt().isAfter(bucket.bestBoughtAt));
                if (best) {
                    bucket.bestUnitPrice = unitPrice;
                    bucket.bestSupermarketName = purchase.getSupermarket().getName();
                    bucket.bestBoughtAt = purchase.getFinishedAt();
                }
                bucket.purchases.add(new HabitPurchase(
                        purchase.getId(),
                        purchase.getSupermarket().getName(),
                        purchase.getFinishedAt(),
                        unitPrice,
                        quantityByBarcode.get(barcode)[0],
                        false));
            }
        }
        for (Bucket bucket : grouped.values()) {
            List<HabitPurchase> marked = new ArrayList<>();
            for (HabitPurchase row : bucket.purchases) {
                marked.add(new HabitPurchase(
                        row.purchaseId(),
                        row.supermarketName(),
                        row.boughtAt(),
                        row.unitPrice(),
                        row.quantity(),
                        row.unitPrice().compareTo(bucket.bestUnitPrice) == 0));
            }
            bucket.purchases.clear();
            bucket.purchases.addAll(marked);
        }
        return grouped;
    }

    private Purchase requireOpen(UUID userId, UUID purchaseId) {
        Purchase purchase = requireOwned(userId, purchaseId);
        if (purchase.getStatus() != PurchaseStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Essa compra já foi salva.");
        }
        return purchase;
    }

    private Purchase requireFinished(UUID userId, UUID purchaseId) {
        Purchase purchase = requireOwned(userId, purchaseId);
        if (purchase.getStatus() != PurchaseStatus.FINISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Salve a compra antes de comparar.");
        }
        return purchase;
    }

    private Purchase requireOwned(UUID userId, UUID purchaseId) {
        return purchases.findByIdAndUserId(purchaseId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compra não encontrada."));
    }

    private static PurchaseItem findItem(Purchase purchase, UUID itemId) {
        return purchase.getItems().stream()
                .filter(item -> itemId.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item não encontrado."));
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static OfferKind offerKind(String raw) {
        if (raw == null || raw.isBlank()) {
            return OfferKind.NONE;
        }
        try {
            return OfferKind.valueOf(raw);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escolha uma oferta da gôndola.");
        }
    }

    private static OfferTerms offerTerms(
            OfferKind kind,
            BigDecimal unitPrice,
            Integer offerTake,
            Integer offerPay,
            Integer offerPercent,
            Integer offerFromQuantity,
            BigDecimal offerFromPrice) {
        return switch (kind) {
            case NONE -> new OfferTerms(null, null, null, null, null);
            case TAKE_PAY -> {
                if (offerTake == null || offerPay == null || offerPay >= offerTake) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No leve e pague, a quantidade paga precisa ser menor do que a levada.");
                }
                yield new OfferTerms(offerTake, offerPay, null, null, null);
            }
            case SECOND_DISCOUNT -> {
                if (offerPercent == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o desconto da segunda unidade.");
                }
                yield new OfferTerms(null, null, offerPercent, null, null);
            }
            case FROM_QUANTITY -> {
                if (offerFromQuantity == null || offerFromPrice == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe a quantidade e o preço da oferta a partir de.");
                }
                BigDecimal fromPrice = money(offerFromPrice);
                if (fromPrice.compareTo(unitPrice) >= 0) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O preço a partir dessa quantidade precisa ser menor que o preço de uma unidade.");
                }
                yield new OfferTerms(null, null, null, offerFromQuantity, fromPrice);
            }
        };
    }

    private static String offerLabel(PurchaseItem item) {
        return switch (item.getOfferKind()) {
            case NONE -> "";
            case TAKE_PAY -> "Leve " + item.getOfferTake() + " pague " + item.getOfferPay();
            case SECOND_DISCOUNT -> "2ª unidade com " + item.getOfferPercent() + "% de desconto";
            case FROM_QUANTITY -> "A partir de " + item.getOfferFromQuantity() + " un. sai por " + currency(item.getOfferFromPrice());
        };
    }

    private Map<String, PurchaseItem> earlierPrices(UUID userId, UUID purchaseId, Instant before, List<String> barcodes) {
        Map<String, PurchaseItem> latest = new LinkedHashMap<>();
        if (barcodes.isEmpty()) {
            return latest;
        }
        for (PurchaseItem item : purchases.findEarlierShelfPrices(userId, purchaseId, before, barcodes)) {
            latest.putIfAbsent(item.getProduct().getBarcode(), item);
        }
        return latest;
    }

    private static PriceRise priceRise(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.signum() <= 0 || current.compareTo(previous) <= 0) {
            return PriceRise.none();
        }
        BigDecimal limit = previous
                .multiply(BigDecimal.valueOf(100L + PRICE_RISE_PERCENT))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        if (current.compareTo(limit) <= 0) {
            return PriceRise.none();
        }
        int percent = current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous, 0, RoundingMode.HALF_UP)
                .intValue();
        return new PriceRise(true, previous, Math.max(percent, PRICE_RISE_PERCENT + 1));
    }

    private record PriceRise(boolean marked, BigDecimal previous, int percent) {
        private static PriceRise none() {
            return new PriceRise(false, null, 0);
        }
    }

    private static String currency(BigDecimal value) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(value);
    }

    private record OfferTerms(Integer take, Integer pay, Integer percent, Integer fromQuantity, BigDecimal fromPrice) {
    }

    @Transactional(readOnly = true)
    public LastPriceResponse lastShelfPrice(UUID userId, String barcode) {
        PurchaseItem previous = earlierPrices(userId, UUID.randomUUID(), OPEN_PURCHASE_HORIZON, List.of(barcode.trim()))
                .get(barcode.trim());
        if (previous == null || previous.getPurchase().getFinishedAt() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Esse produto ainda não foi comprado.");
        }
        return new LastPriceResponse(previous.getUnitPrice(), previous.getPurchase().getFinishedAt());
    }

    private PurchaseResponse toResponse(Purchase purchase) {
        Instant before = purchase.getFinishedAt() == null ? OPEN_PURCHASE_HORIZON : purchase.getFinishedAt();
        Map<String, PurchaseItem> previousByBarcode = earlierPrices(
                purchase.getUserId(),
                purchase.getId(),
                before,
                purchase.getItems().stream().map(item -> item.getProduct().getBarcode()).distinct().toList());
        List<ItemResponse> items = purchase.getItems().stream().map(item -> {
            Product product = item.getProduct();
            PurchaseItem previous = previousByBarcode.get(product.getBarcode());
            PriceRise rise = priceRise(item.getUnitPrice(), previous == null ? null : previous.getUnitPrice());
            return new ItemResponse(
                    item.getId(),
                    product.getBarcode(),
                    product.getName(),
                    product.getBrand(),
                    product.getImageUrl(),
                    product.getPackageSize(),
                    item.getUnitPrice(),
                    item.getQuantity(),
                    item.getLineTotal(),
                    item.getOfferKind().name(),
                    offerLabel(item),
                    item.getOfferTake(),
                    item.getOfferPay(),
                    item.getOfferPercent(),
                    item.getOfferFromQuantity(),
                    item.getOfferFromPrice(),
                    rise.marked(),
                    rise.previous(),
                    rise.percent());
        }).toList();
        return new PurchaseResponse(
                purchase.getId(),
                purchase.getStatus().name(),
                purchase.getSupermarket().getId(),
                purchase.getSupermarket().getName(),
                purchase.getStartedAt(),
                purchase.getFinishedAt(),
                purchase.getBudget(),
                purchase.total(),
                items.size(),
                items,
                purchase.getShoppingList() == null ? null : purchase.getShoppingList().getId(),
                purchase.getShoppingList() == null ? null : purchase.getShoppingList().getName(),
                plan(purchase));
    }

    private static List<PlanItemResponse> plan(Purchase purchase) {
        ShoppingList list = purchase.getShoppingList();
        if (list == null) {
            return List.of();
        }
        List<String> boughtNames = purchase.getItems().stream()
                .map(item -> fold(item.getProduct().getName()))
                .toList();
        return list.getItems().stream()
                .map(item -> new PlanItemResponse(item.getId(), item.getName(), bought(item, boughtNames)))
                .toList();
    }

    private static boolean bought(ShoppingListItem planned, List<String> boughtNames) {
        String wanted = fold(planned.getName());
        if (wanted.length() < 3) {
            return boughtNames.stream().anyMatch(name -> name.equals(wanted));
        }
        return boughtNames.stream().anyMatch(name -> name.equals(wanted) || name.contains(wanted));
    }

    private static String fold(String value) {
        String plain = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static PurchaseSide side(Purchase purchase) {
        return new PurchaseSide(
                purchase.getId(),
                purchase.getSupermarket().getName(),
                purchase.getStartedAt(),
                purchase.total(),
                purchase.getItems().size());
    }

    private static Map<String, Aggregate> aggregate(Purchase purchase) {
        Map<String, Aggregate> grouped = new LinkedHashMap<>();
        for (PurchaseItem item : purchase.getItems()) {
            Product product = item.getProduct();
            grouped.merge(
                    product.getBarcode(),
                    new Aggregate(product.getName(), item.getQuantity(), item.getLineTotal()),
                    (left, right) -> new Aggregate(
                            left.name(),
                            left.quantity() + right.quantity(),
                            left.total().add(right.total())));
        }
        return grouped;
    }

    private static List<String> union(Map<String, Aggregate> left, Map<String, Aggregate> right) {
        List<String> codes = new ArrayList<>(left.keySet());
        right.keySet().stream().filter(code -> !left.containsKey(code)).forEach(codes::add);
        return codes;
    }

    private static final class Bucket {
        private final Product product;
        private final Instant comparedSince;
        private final boolean threeMonthLimit;
        private int timesBought;
        private BigDecimal bestUnitPrice;
        private String bestSupermarketName;
        private Instant bestBoughtAt;
        private final List<HabitPurchase> purchases = new ArrayList<>();

        private Bucket(Product product, Instant comparedSince, boolean threeMonthLimit) {
            this.product = product;
            this.comparedSince = comparedSince;
            this.threeMonthLimit = threeMonthLimit;
        }
    }

    private record Aggregate(String name, int quantity, BigDecimal total) {

        BigDecimal unitPrice() {
            if (quantity == 0) {
                return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            }
            return total.divide(BigDecimal.valueOf(quantity), 2, RoundingMode.HALF_UP);
        }
    }
}
