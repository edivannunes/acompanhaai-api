package com.acompanhaai.purchase;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class LinePricing {

    private LinePricing() {
    }

    static BigDecimal total(
            BigDecimal unitPrice,
            int quantity,
            OfferKind kind,
            Integer take,
            Integer pay,
            Integer percent,
            Integer fromQuantity,
            BigDecimal fromPrice) {
        OfferKind offer = kind == null ? OfferKind.NONE : kind;
        BigDecimal total = switch (offer) {
            case NONE -> unitPrice.multiply(BigDecimal.valueOf(quantity));
            case TAKE_PAY -> unitPrice.multiply(BigDecimal.valueOf(paidUnits(quantity, take, pay)));
            case SECOND_DISCOUNT -> secondUnitDiscount(unitPrice, quantity, percent);
            case FROM_QUANTITY -> (quantity >= fromQuantity ? fromPrice : unitPrice).multiply(BigDecimal.valueOf(quantity));
        };
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private static int paidUnits(int quantity, int take, int pay) {
        int groups = quantity / take;
        int remainder = quantity % take;
        return groups * pay + remainder;
    }

    private static BigDecimal secondUnitDiscount(BigDecimal unitPrice, int quantity, int percent) {
        BigDecimal discounted = unitPrice
                .multiply(BigDecimal.valueOf(100 - percent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        int pairs = quantity / 2;
        int remainder = quantity % 2;
        return unitPrice.add(discounted).multiply(BigDecimal.valueOf(pairs)).add(unitPrice.multiply(BigDecimal.valueOf(remainder)));
    }
}
