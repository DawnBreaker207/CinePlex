package com.dawn.cinema.repository;

import com.dawn.cinema.model.SeatBasePrice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SeatBasePriceRepository extends JpaRepository<SeatBasePrice, String> {
    List<SeatBasePrice> findAllByOrderBySeatTypeAsc();
}
