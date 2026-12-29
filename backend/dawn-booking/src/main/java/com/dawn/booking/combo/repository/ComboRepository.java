package com.dawn.booking.combo.repository;

import com.dawn.booking.combo.model.Combo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComboRepository extends JpaRepository<Combo, Long> {
    List<Combo> findByIsActiveTrueOrderBySortOrderAscIdAsc();

    List<Combo> findAllByOrderBySortOrderAscIdAsc();

    List<Combo> findByIdInAndIsActiveTrue(List<Long> ids);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);
}
