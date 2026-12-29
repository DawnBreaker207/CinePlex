package com.dawn.cinema.repository;

import com.dawn.cinema.model.Theater;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TheaterRepository extends JpaRepository<Theater, Long> {
    Page<Theater> findByIsActiveTrue(Pageable pageable);

    Page<Theater> findByLocationContainingIgnoreCaseAndIsActiveTrue(String location, Pageable pageable);

    Optional<Theater> findByIdAndIsActiveTrue(Long id);

    Theater findByName(String theaterName);
}
