package com.dawn.cinema.repository;

import com.dawn.cinema.model.Showtime;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Showtime s WHERE s.id = :id")
    Optional<Showtime> findByIdForUpdate(@Param("id") Long id);

    List<Showtime> findByShowDate(LocalDate date);

    @Query("""
            SELECT s FROM Showtime s
            JOIN Room r ON s.roomId = r.id
            JOIN Theater t ON r.theaterId = t.id
            WHERE s.showDate = :date AND r.isActive = true AND t.isActive = true
            """)
    List<Showtime> findActiveByShowDate(@Param("date") LocalDate date);

    List<Showtime> findByRoomIdAndShowDate(Long roomId, LocalDate showDate);

    List<Showtime> findByIdIn(List<Long> ids);

    Page<Showtime> findByMovieId(Long movieId, Pageable pageable);

    @Query("""
            SELECT s FROM Showtime s
            JOIN Room r ON s.roomId = r.id
            JOIN Theater t ON r.theaterId = t.id
            WHERE s.movieId = :movieId AND r.isActive = true AND t.isActive = true
            """)
    Page<Showtime> findByMovieIdInActiveRooms(@Param("movieId") Long movieId, Pageable pageable);

    @Query("""
            SELECT s FROM Showtime s
            JOIN Room r ON s.roomId = r.id
            JOIN Theater t ON r.theaterId = t.id
            WHERE s.movieId = :movieId
              AND r.isActive = true
              AND t.isActive = true
              AND s.status = 'ACTIVE'
              AND (s.showDate > :cutoffDate OR (s.showDate = :cutoffDate AND s.showTime > :cutoffTime))
            ORDER BY s.showDate ASC, s.showTime ASC
            """)
    Page<Showtime> findActiveUpcomingByMovieId(
            @Param("movieId") Long movieId,
            @Param("cutoffDate") LocalDate cutoffDate,
            @Param("cutoffTime") LocalTime cutoffTime,
            Pageable pageable);

    @Query("""
            SELECT s.id FROM Showtime s JOIN Room r ON s.roomId = r.id JOIN Theater t ON r.theaterId = t.id
            WHERE r.theaterId = :theaterId AND r.isActive = true AND t.isActive = true AND s.status = 'ACTIVE'
            """)
    List<Long> findShowtimeByTheaterId(@Param("theaterId") Long theaterId);

    @Query("""
            SELECT r.theaterId, s.id FROM Showtime s JOIN Room r ON s.roomId = r.id JOIN Theater t ON r.theaterId = t.id
            WHERE r.theaterId IN :theaterIds AND r.isActive = true AND t.isActive = true AND s.status = 'ACTIVE'
            """)
    List<Object[]> findShowtimeByTheaterIds(@Param("theaterIds") List<Long> theaterIds);

    @Query(value = """
               SELECT s FROM Showtime s
               JOIN Room r ON s.roomId = r.id
               WHERE
                  r.isActive = true
               AND (:theaterId IS NULL OR r.theaterId = :theaterId)
               AND (:from IS NULL OR :to IS NULL OR (s.showDate BETWEEN :from AND :to))
               AND (:includePast = true OR (
                   s.status = 'ACTIVE'
                   AND (s.showDate > :cutoffDate OR (s.showDate = :cutoffDate AND s.showTime > :cutoffTime))
               ))
               ORDER BY s.showDate ASC, s.showTime ASC
            """)
    Page<Showtime> findByTheater(
            @Param("theaterId") Long theaterId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("includePast") boolean includePast,
            @Param("cutoffDate") LocalDate cutoffDate,
            @Param("cutoffTime") LocalTime cutoffTime,
            Pageable pageable);

    List<Showtime> findByShowDateAndMovieId(LocalDate date, Long movieId);

    @Query("""
            SELECT s FROM Showtime s
            JOIN Room r ON s.roomId = r.id
            JOIN Theater t ON r.theaterId = t.id
            WHERE s.movieId = :movieId AND s.showDate >= :date AND s.status = 'ACTIVE'
              AND r.isActive = true AND t.isActive = true
            ORDER BY s.showDate ASC, s.showTime ASC
            """)
    List<Showtime> findAvailableByMovieIdFromDate(@Param("movieId") Long movieId, @Param("date") LocalDate date);

    @Query("""
            SELECT s FROM Showtime s
            JOIN Room r ON s.roomId = r.id
            JOIN Theater t ON r.theaterId = t.id
            WHERE s.showDate >= :date AND s.status = 'ACTIVE'
              AND r.isActive = true AND t.isActive = true
            ORDER BY s.showDate ASC, s.showTime ASC
            """)
    List<Showtime> findAvailableShowtimeFromDate(@Param("date") LocalDate date);
}
