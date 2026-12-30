package com.dawn.booking.repository;

import com.dawn.booking.dto.request.ReservationFilterRequest;
import com.dawn.booking.model.Reservation;
import com.dawn.common.core.constant.ReservationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    @Query("SELECT r FROM Reservation r WHERE r.reservationCode = :reservationCode AND r.isDeleted = false")
    Optional<Reservation> findByReservationCode(@Param("reservationCode") String reservationCode);

    @Query(value = """
              SELECT r FROM Reservation AS r
                   WHERE
                          (:#{#reservation.getQuery()} IS NULL OR r.reservationCode LIKE CONCAT(:#{#reservation.getQuery()}, '%') )
                          AND (:#{#reservation.getUserId()} IS NULL OR r.userId = :#{#reservation.getUserId()})
                         AND (:#{#reservation.getReservationStatus()} IS NULL OR r.reservationStatus = :#{#reservation.getReservationStatus()})
                         AND (
                            :#{#reservation.getStartDate()} IS NULL
                            OR :#{#reservation.getEndDate()} IS NULL
                            OR ( r.createdAt  BETWEEN :#{#startDate} AND :#{#endDate}) )
                         AND (:#{#reservation.getTotalAmount()} IS NULL OR r.totalAmount = :#{#reservation.getTotalAmount()})
                         AND (:#{#reservation.getIsPaid()} IS NULL OR r.isPaid = :#{#reservation.getIsPaid()})
                         AND r.isDeleted = false
            """)
    Page<Reservation> findAllWithFilter(ReservationFilterRequest reservation, Instant startDate, Instant endDate, Pageable pageable);

    @Query("""
            SELECT r FROM Reservation r
            WHERE r.userId = :userId AND r.reservationStatus = :status AND r.isDeleted = false
            ORDER BY r.createdAt DESC
            """)
    Page<Reservation> findAllByUserIdAndReservationStatusOrderByCreatedAtDesc(
            @Param("userId") Long userId, @Param("status") ReservationStatus status, Pageable pageable);

    @Query("""
            SELECT r FROM Reservation r
            WHERE r.showtimeId = :showtimeId AND r.reservationStatus IN :statuses AND r.isDeleted = false
            """)
    List<Reservation> findByShowtimeIdAndReservationStatusIn(
            @Param("showtimeId") Long showtimeId, @Param("statuses") List<ReservationStatus> statuses);

    @Query("""
            SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END FROM Reservation r
            WHERE r.showtimeId = :showtimeId AND r.reservationStatus IN :statuses AND r.isDeleted = false
            """)
    boolean existsByShowtimeIdAndReservationStatusIn(
            @Param("showtimeId") Long showtimeId, @Param("statuses") List<ReservationStatus> statuses);

    @Query("SELECT r FROM Reservation r WHERE r.idempotencyKey = :idempotencyKey AND r.isDeleted = false")
    Optional<Reservation> findByIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);

    // Bounded batch; each row is expired in its own transaction by ExpirationJob.
    List<Reservation> findTop200ByIsDeletedFalseAndReservationStatusAndExpiredAtBeforeOrderByExpiredAtAsc(
            ReservationStatus status, Instant now);

    List<Reservation> findByCreatedAtBetweenAndIsDeletedFalseOrderByCreatedAtDesc(Instant start, Instant end);

    List<Reservation> findByCollectedAtBetweenAndIsDeletedFalse(Instant start, Instant end);

    List<Reservation> findTop20ByCustomerPhoneAndCreatedAtAfterAndIsDeletedFalseOrderByCreatedAtDesc(
            String customerPhone, Instant after);

    @Query("SELECT r.reservationCode FROM Reservation r WHERE r.userId = :userId AND r.isDeleted = false ORDER BY r.createdAt DESC")
    List<String> findCodesByUserId(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Reservation r
            SET r.collectedAt = :collectedAt, r.collectedBy = :collectedBy, r.version = r.version + 1
            WHERE r.reservationCode = :reservationCode
              AND r.reservationStatus = :confirmedStatus
              AND r.collectedAt IS NULL
              AND r.isDeleted = false
            """)
    int markTicketsCollected(@Param("reservationCode") String reservationCode,
                             @Param("confirmedStatus") ReservationStatus confirmedStatus,
                             @Param("collectedAt") Instant collectedAt,
                             @Param("collectedBy") Long collectedBy);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Reservation r SET r.customerName = null, r.customerPhone = null WHERE r.userId = :userId")
    int anonymizeCustomerPiiByUserId(@Param("userId") Long userId);
}

