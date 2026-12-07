package com.acompanhaai.purchase;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseRepository extends JpaRepository<Purchase, UUID> {

    @EntityGraph("Purchase.detail")
    List<Purchase> findByUserIdOrderByStartedAtDesc(UUID userId);

    @EntityGraph("Purchase.detail")
    List<Purchase> findByUserIdAndStatusOrderByStartedAtDesc(UUID userId, PurchaseStatus status);

    @EntityGraph("Purchase.detail")
    Optional<Purchase> findByIdAndUserId(UUID id, UUID userId);

    @EntityGraph("Purchase.detail")
    Optional<Purchase> findFirstByUserIdAndStatusOrderByStartedAtDesc(UUID userId, PurchaseStatus status);

    boolean existsByUserIdAndStatus(UUID userId, PurchaseStatus status);

    @Modifying(clearAutomatically = true)
    @Query("update Purchase purchase set purchase.shoppingList = null where purchase.userId = :userId and purchase.shoppingList.id = :listId")
    void detachShoppingList(@Param("userId") UUID userId, @Param("listId") UUID listId);

    @Query("""
            select item from PurchaseItem item
            join fetch item.purchase purchase
            join fetch item.product product
            where purchase.userId = :userId
              and purchase.status = com.acompanhaai.purchase.PurchaseStatus.FINISHED
              and purchase.id <> :purchaseId
              and purchase.finishedAt < :before
              and product.barcode in :barcodes
            order by purchase.finishedAt desc, item.id desc
            """)
    List<PurchaseItem> findEarlierShelfPrices(
            @Param("userId") UUID userId,
            @Param("purchaseId") UUID purchaseId,
            @Param("before") Instant before,
            @Param("barcodes") Collection<String> barcodes);
}
