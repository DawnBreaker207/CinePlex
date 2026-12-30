package com.dawn.cinema.helper;

import com.dawn.cinema.model.Room;
import com.dawn.cinema.model.Theater;
import com.dawn.cinema.repository.RoomRepository;
import com.dawn.cinema.repository.TheaterRepository;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ShowtimeVenueHelper {

    private final TheaterRepository theaterRepository;
    private final RoomRepository roomRepository;

    public Theater requireActiveTheater(Long theaterId) {
        return theaterRepository.findByIdAndIsActiveTrue(theaterId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.THEATER_NOT_FOUND.format()));
    }

    public Room resolveRoomForAdd(Long theaterId, Long roomId) {
        if (roomId != null) {
            return roomRepository.findById(roomId)
                    .filter(r -> Boolean.TRUE.equals(r.getIsActive()))
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ROOM_NOT_FOUND.format()));
        }
        List<Room> rooms = roomRepository.findByTheaterIdAndIsActiveTrue(theaterId);
        if (rooms.isEmpty()) {
            throw new IllegalArgumentException("No active rooms found for theater: " + theaterId);
        }
        return rooms.getFirst();
    }

    public Long resolveRoomIdForUpdate(Long currentRoomId, Long requestedTheaterId) {
        if (requestedTheaterId != null) {
            requireActiveTheater(requestedTheaterId);
            List<Room> rooms = roomRepository.findByTheaterIdAndIsActiveTrue(requestedTheaterId);
            if (rooms.isEmpty()) {
                throw new IllegalArgumentException("No active rooms found for theater: " + requestedTheaterId);
            }
            return rooms.getFirst().getId();
        }
        Room room = roomRepository.findById(currentRoomId)
                .filter(existingRoom -> Boolean.TRUE.equals(existingRoom.getIsActive()))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ROOM_NOT_FOUND.format()));
        requireActiveTheater(room.getTheaterId());
        return currentRoomId;
    }
}
