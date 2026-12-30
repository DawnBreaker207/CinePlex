package com.dawn.booking.repository;

import com.dawn.booking.model.LoyaltyTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoyaltyTransactionRepository extends JpaRepository<LoyaltyTransaction, Long> {
    boolean existsByTxTypeAndReferenceCode(String txType, String referenceCode);
    List<LoyaltyTransaction> findTop30ByUserIdOrderByCreatedAtDesc(Long userId);
}
