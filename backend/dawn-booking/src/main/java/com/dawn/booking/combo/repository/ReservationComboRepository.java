package com.dawn.booking.combo.repository;

import com.dawn.booking.combo.model.ReservationCombo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface ReservationComboRepository extends JpaRepository<ReservationCombo, Long> {
    List<ReservationCombo> findByReservationIdOrderByIdAsc(Long reservationId);

    void deleteByReservationId(Long reservationId);

    @Query("SELECT COALESCE(SUM(rc.subtotal), 0) FROM ReservationCombo rc WHERE rc.reservationId = :reservationId")
    BigDecimal sumSubtotalByReservationId(@Param("reservationId") Long reservationId);
}
