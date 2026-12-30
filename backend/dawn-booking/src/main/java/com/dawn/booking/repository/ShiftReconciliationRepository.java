package com.dawn.booking.repository;

import com.dawn.booking.model.ShiftReconciliation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ShiftReconciliationRepository extends JpaRepository<ShiftReconciliation, Long> {
    Optional<ShiftReconciliation> findByShiftDateAndShiftLabel(LocalDate shiftDate, String shiftLabel);
    List<ShiftReconciliation> findTop20ByOrderByClosedAtDesc();
}
