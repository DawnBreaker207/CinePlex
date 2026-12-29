package com.dawn.cinema.repository;

import com.dawn.cinema.model.SeatTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SeatTemplateRepository extends JpaRepository<SeatTemplate, Long> {
    List<SeatTemplate> findByRoomId(Long roomId);

    List<SeatTemplate> findByRoomIdAndIsActiveTrue(Long roomId);

    long countByRoomIdAndIsActiveTrue(Long roomId);

    interface RoomSeatCount {
        Long getRoomId();
        Long getSeatCount();
    }

    @Query("""
            SELECT s.roomId AS roomId, COUNT(s) AS seatCount
            FROM SeatTemplate s
            WHERE s.roomId IN :roomIds AND s.isActive = true
            GROUP BY s.roomId
            """)
    List<RoomSeatCount> countActiveByRoomIds(@Param("roomIds") List<Long> roomIds);
}
