package com.dawn.booking.combo.repository;

import com.dawn.booking.combo.model.ComboOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ComboOrderRepository extends JpaRepository<ComboOrder, Long> {
    Optional<ComboOrder> findByOrderCode(String orderCode);

    List<ComboOrder> findByStatusOrderByCreatedAtAsc(ComboOrder.Status status);

    List<ComboOrder> findByCreatedAtBetweenOrderByCreatedAtDesc(Instant start, Instant end);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE ComboOrder o
            SET o.status = :nextStatus, o.collectedAt = :collectedAt, o.collectedBy = :collectedBy, o.version = o.version + 1
            WHERE o.orderCode = :orderCode AND o.status = :expectedStatus
            """)
    int markCollectedIfStatus(@Param("orderCode") String orderCode,
                              @Param("expectedStatus") ComboOrder.Status expectedStatus,
                              @Param("nextStatus") ComboOrder.Status nextStatus,
                              @Param("collectedAt") Instant collectedAt,
                              @Param("collectedBy") Long collectedBy);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE ComboOrder o SET o.customerName = null WHERE o.userId = :userId")
    int anonymizeCustomerPiiByUserId(@Param("userId") Long userId);
}
