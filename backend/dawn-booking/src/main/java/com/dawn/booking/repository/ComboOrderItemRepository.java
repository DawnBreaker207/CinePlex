package com.dawn.booking.repository;

import com.dawn.booking.model.ComboOrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComboOrderItemRepository extends JpaRepository<ComboOrderItem, Long> {
    List<ComboOrderItem> findByComboOrderIdInOrderByIdAsc(List<Long> orderIds);

    List<ComboOrderItem> findByComboOrderIdOrderByIdAsc(Long orderId);
}
