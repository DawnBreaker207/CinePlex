package com.dawn.cinema.service;

import com.dawn.cinema.dto.response.RoomResponse;

import java.util.List;

public interface RoomToolsService {

    record RoomPreset(String code, String label, int rows, int seatsPerRow, int capacity, List<String> vipRows) {
    }

    List<RoomPreset> listPresets();

    RoomResponse cloneRoom(Long sourceRoomId, String newName);

    void mergeCoupleSeats(Long roomId, Long leftSeatId, Long rightSeatId);

    void splitCoupleSeats(Long roomId, Long leftSeatId, Long rightSeatId);
}
