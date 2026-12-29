package com.dawn.booking.repository;

import com.dawn.booking.model.ShowtimeWaitlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShowtimeWaitlistRepository extends JpaRepository<ShowtimeWaitlist, Long> {
    Optional<ShowtimeWaitlist> findByShowtimeIdAndUserId(Long showtimeId, Long userId);
    List<ShowtimeWaitlist> findByShowtimeIdAndStatusOrderByCreatedAtAsc(Long showtimeId, String status);
    List<ShowtimeWaitlist> findByUserIdOrderByCreatedAtDesc(Long userId);
    long countByShowtimeIdAndStatus(Long showtimeId, String status);
}
