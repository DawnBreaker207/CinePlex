package com.dawn.cinema.service.impl;

import com.dawn.cinema.dto.response.RoomResponse;
import com.dawn.cinema.model.Room;
import com.dawn.cinema.model.SeatTemplate;
import com.dawn.cinema.repository.RoomRepository;
import com.dawn.cinema.repository.SeatTemplateRepository;
import com.dawn.cinema.service.RoomToolsService;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.SeatType;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class RoomToolsServiceImpl implements RoomToolsService {

    private static final List<RoomPreset> PRESETS = List.of(
            new RoomPreset("SMALL", "Phòng nhỏ (~60 ghế)", 6, 10, 60, List.of("D", "E")),
            new RoomPreset("MEDIUM", "Phòng tiêu chuẩn (~120 ghế)", 10, 12, 120, List.of("F", "G", "H")),
            new RoomPreset("LARGE", "Phòng lớn IMAX (~192 ghế)", 12, 16, 192, List.of("G", "H", "I", "J"))
    );

    private final RoomRepository roomRepository;
    private final SeatTemplateRepository seatTemplateRepository;

    @Override
    public List<RoomPreset> listPresets() {
        return PRESETS;
    }

    @Override
    @Transactional
    public RoomResponse cloneRoom(Long sourceRoomId, String newName) {
        Room source = roomRepository.findById(sourceRoomId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ROOM_NOT_FOUND.format()));
        String trimmed = newName.trim();
        Room cloned = roomRepository.saveAndFlush(Room.builder()
                .theaterId(source.getTheaterId())
                .name(trimmed)
                .roomType(source.getRoomType())
                .totalSeats(source.getTotalSeats())
                .isActive(true)
                .build());

        List<SeatTemplate> templates = seatTemplateRepository.findByRoomIdAndIsActiveTrue(sourceRoomId);
        List<SeatTemplate> copies = templates.stream()
                .map(s -> (SeatTemplate) SeatTemplate.builder()
                        .roomId(cloned.getId())
                        .rowLabel(s.getRowLabel())
                        .seatNumber(s.getSeatNumber())
                        .seatType(s.getSeatType())
                        .posX(s.getPosX())
                        .posY(s.getPosY())
                        .isActive(true)
                        .build())
                .toList();
        if (!copies.isEmpty()) {
            seatTemplateRepository.saveAll(copies);
        }

        return RoomResponse.builder()
                .id(cloned.getId())
                .theaterId(cloned.getTheaterId())
                .name(cloned.getName())
                .roomType(cloned.getRoomType())
                .totalSeats(cloned.getTotalSeats())
                .seatCount(copies.size())
                .build();
    }

    @Override
    @Transactional
    public void mergeCoupleSeats(Long roomId, Long leftSeatId, Long rightSeatId) {
        SeatTemplate left = requireSeatInRoom(roomId, leftSeatId);
        SeatTemplate right = requireSeatInRoom(roomId, rightSeatId);
        if (!Objects.equals(left.getRowLabel(), right.getRowLabel())
                || Math.abs(left.getSeatNumber() - right.getSeatNumber()) != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Couple seats must be adjacent in the same row");
        }
        left.setSeatType(SeatType.COUPLE.name());
        right.setSeatType(SeatType.COUPLE.name());
        seatTemplateRepository.saveAll(List.of(left, right));
    }

    @Override
    @Transactional
    public void splitCoupleSeats(Long roomId, Long leftSeatId, Long rightSeatId) {
        SeatTemplate left = requireSeatInRoom(roomId, leftSeatId);
        SeatTemplate right = requireSeatInRoom(roomId, rightSeatId);
        left.setSeatType(SeatType.NORMAL.name());
        right.setSeatType(SeatType.NORMAL.name());
        seatTemplateRepository.saveAll(List.of(left, right));
    }

    private SeatTemplate requireSeatInRoom(Long roomId, Long seatId) {
        SeatTemplate seat = seatTemplateRepository.findById(seatId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SEAT_TEMPLATE_NOT_FOUND.format()));
        if (!Objects.equals(seat.getRoomId(), roomId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.PERMISSION_FORBIDDEN.format());
        }
        return seat;
    }
}
