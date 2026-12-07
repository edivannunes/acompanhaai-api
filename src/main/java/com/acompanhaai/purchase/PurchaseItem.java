package com.acompanhaai.purchase;

import com.acompanhaai.catalog.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "purchase_items")
public class PurchaseItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_id", nullable = false)
    private Purchase purchase;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private OfferKind offerKind;

    private Integer offerTake;

    private Integer offerPay;

    private Integer offerPercent;

    private Integer offerFromQuantity;

    @Column(precision = 12, scale = 2)
    private BigDecimal offerFromPrice;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTotal;

    public UUID getId() {
        return id;
    }

    public Purchase getPurchase() {
        return purchase;
    }

    public void setPurchase(Purchase purchase) {
        this.purchase = purchase;
    }

    public Product getProduct() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public OfferKind getOfferKind() {
        return offerKind == null ? OfferKind.NONE : offerKind;
    }

    public void setOfferKind(OfferKind offerKind) {
        this.offerKind = offerKind;
    }

    public Integer getOfferTake() {
        return offerTake;
    }

    public void setOfferTake(Integer offerTake) {
        this.offerTake = offerTake;
    }

    public Integer getOfferPay() {
        return offerPay;
    }

    public void setOfferPay(Integer offerPay) {
        this.offerPay = offerPay;
    }

    public Integer getOfferPercent() {
        return offerPercent;
    }

    public void setOfferPercent(Integer offerPercent) {
        this.offerPercent = offerPercent;
    }

    public Integer getOfferFromQuantity() {
        return offerFromQuantity;
    }

    public void setOfferFromQuantity(Integer offerFromQuantity) {
        this.offerFromQuantity = offerFromQuantity;
    }

    public BigDecimal getOfferFromPrice() {
        return offerFromPrice;
    }

    public void setOfferFromPrice(BigDecimal offerFromPrice) {
        this.offerFromPrice = offerFromPrice;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }

    public boolean sameOffer(OfferKind kind, Integer take, Integer pay, Integer percent, Integer fromQuantity, BigDecimal fromPrice) {
        if (getOfferKind() != kind) {
            return false;
        }
        return switch (kind) {
            case NONE -> true;
            case TAKE_PAY -> Objects.equals(offerTake, take) && Objects.equals(offerPay, pay);
            case SECOND_DISCOUNT -> Objects.equals(offerPercent, percent);
            case FROM_QUANTITY -> Objects.equals(offerFromQuantity, fromQuantity)
                    && offerFromPrice != null
                    && fromPrice != null
                    && offerFromPrice.compareTo(fromPrice) == 0;
        };
    }

    public void recalculate() {
        this.lineTotal = LinePricing.total(
                unitPrice,
                quantity,
                getOfferKind(),
                offerTake,
                offerPay,
                offerPercent,
                offerFromQuantity,
                offerFromPrice);
    }
}
