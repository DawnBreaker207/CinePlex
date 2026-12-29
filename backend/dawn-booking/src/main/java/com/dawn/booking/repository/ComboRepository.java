package com.dawn.booking.repository;

import com.dawn.booking.model.Combo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComboRepository extends JpaRepository<Combo, Long> {
    List<Combo> findByIsActiveTrueOrderBySortOrderAscIdAsc();

    List<Combo> findByIdInAndIsActiveTrue(List<Long> ids);
}
