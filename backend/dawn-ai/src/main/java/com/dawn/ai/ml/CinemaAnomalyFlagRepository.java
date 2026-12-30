package com.dawn.ai.ml;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CinemaAnomalyFlagRepository extends JpaRepository<CinemaAnomalyFlag, Long> {
    Page<CinemaAnomalyFlag> findByStatusOrderByDetectedAtDesc(String status, Pageable pageable);

    Page<CinemaAnomalyFlag> findAllByOrderByDetectedAtDesc(Pageable pageable);
}
