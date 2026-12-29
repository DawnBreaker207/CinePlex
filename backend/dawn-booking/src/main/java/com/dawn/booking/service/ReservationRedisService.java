package com.dawn.booking.service;

import com.dawn.booking.dto.response.ReservationRedisDTO;
import com.dawn.booking.dto.response.SseDTO;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.RedisStorageException;
import com.dawn.common.core.exception.wrapper.ReservationExpiredException;
import com.dawn.common.infra.redis.RedisKeyHelper;
import com.dawn.common.infra.redis.service.RedisService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class ReservationRedisService {

    static Duration HOLD_TIMEOUT = Duration.ofMinutes(Constants.RESERVATION_HOLD_MINUTES);

    RedisService redisService;
    ObjectMapper mapper;
    SeatLockRedisService seatLockRedisService;

    public void saveReservationInit(String reservationId, Map<String, String> data, Duration ttl) {
        String key = RedisKeyHelper.reservationHoldKey(reservationId);
        redisService.putHash(key, data, ttl);
    }

    public void saveIdempotencyIndex(String idempotencyKey, String reservationId, Duration ttl) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        redisService.set(RedisKeyHelper.reservationIdempotencyKey(idempotencyKey), reservationId, ttl);
    }

    public String getReservationIdByIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return null;
        }
        Object val = redisService.get(RedisKeyHelper.reservationIdempotencyKey(idempotencyKey));
        return val != null ? String.valueOf(val) : null;
    }

    public void deleteIdempotencyIndex(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        redisService.delete(RedisKeyHelper.reservationIdempotencyKey(idempotencyKey));
    }

    public Long getReservationTtl(String reservationId) {
        return redisService.getTimeToLive(RedisKeyHelper.reservationHoldKey(reservationId));
    }

    public Map<Object, Object> getReservationData(String reservationId) {
        return redisService.getHash(RedisKeyHelper.reservationHoldKey(reservationId));
    }

    public void updateReservationSeats(String reservationId, List<Long> seats) {
        updateReservationSeats(reservationId, seats, null);
    }

    public void updateReservationSeats(String reservationId, List<Long> seats, Map<Long, BigDecimal> prices) {
        try {
            String key = RedisKeyHelper.reservationHoldKey(reservationId);
            Map<Object, Object> existing = redisService.getHash(key);
            Map<String, String> updates = new HashMap<>();

            updates.put(Constants.REDIS_SEAT_IDS, mapper.writeValueAsString(seats));
            if (prices != null && !prices.isEmpty()) {
                updates.put(Constants.REDIS_SEAT_PRICES, mapper.writeValueAsString(prices));
            }
            if (existing != null && existing.get(Constants.REDIS_VOUCHER_CODE) != null) {
                updates.put(Constants.REDIS_VOUCHER_CODE, (String) existing.get(Constants.REDIS_VOUCHER_CODE));
            }

            redisService.putHash(key, updates, HOLD_TIMEOUT);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize seats for reservation {}: {}", reservationId, e.getMessage(), e);
        }
    }

    public void deleteReservation(String reservationId) {
        String key = RedisKeyHelper.reservationHoldKey(reservationId);
        redisService.delete(key);
    }

    public Boolean lockSeat(Long seatId, String ownerKey, Duration ttl) {
        return seatLockRedisService.lockSeat(seatId, ownerKey, ttl);
    }

    public String getSeatOwner(Long seatId) {
        return seatLockRedisService.getSeatOwner(seatId);
    }

    public void refreshSeatLockIfOwner(Long seatId, String ownerKey, Duration ttl) {
        seatLockRedisService.refreshSeatLockIfOwner(seatId, ownerKey, ttl);
    }

    public Boolean deleteSeatLockIfOwner(Long seatId, String expectedOwner) {
        return seatLockRedisService.deleteSeatLockIfOwner(seatId, expectedOwner);
    }

    public void publishSeatEvent(Long showtimeId, Map<String, Object> event) {
        seatLockRedisService.publishSeatEvent(showtimeId, event);
    }

    public List<Long> acquireSeatLock(List<Long> seatIds, List<SeatResponse> seats, String redisKey) {
        return seatLockRedisService.acquireSeatLock(seatIds, seats, redisKey);
    }

    public void validateSeatLocks(String reservationId, List<Long> seatIds) {
        seatLockRedisService.validateSeatLocks(reservationId, seatIds);
    }

    public Long safeParseLong(String value, String fieldName) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            log.error("Invalid {} format in Redis: {}", fieldName, value);
            throw new RedisStorageException(ErrorCode.INVALID_REDIS_FORMAT.format(fieldName));
        }
    }

    public void cleanupRedisLocks(String reservationId, List<SeatResponse> seats) {
        String redisKey = RedisKeyHelper.reservationHoldKey(reservationId);
        for (SeatResponse seat : seats) {
            Boolean deleted = deleteSeatLockIfOwner(seat.getId(), redisKey);
            if (deleted) {
                log.debug("Deleted lock for seat {}", seat.getId());
            } else {
                String currentOwner = getSeatOwner(seat.getId());
                log.warn("Lock for seat {} has unexpected owner: {}. Expected: {}",
                        seat.getId(), currentOwner, redisKey);
            }
        }
        deleteReservation(reservationId);
    }

    public void deleteSeatLocks(List<Long> seatIds, String reservationId) {
        seatLockRedisService.deleteSeatLocks(seatIds, reservationId);
    }

    public ReservationRedisDTO getReservationSession(String reservationId) {
        Map<Object, Object> data = getReservationData(reservationId);
        if (data == null || data.isEmpty()) {
            throw new ReservationExpiredException(ErrorCode.RESERVATION_EXPIRED.format());
        }

        Long userId = safeParseLong((String) data.get(Constants.REDIS_USER_ID), Constants.REDIS_USER_ID);
        Long showtimeId = safeParseLong((String) data.get(Constants.REDIS_SHOWTIME_ID), Constants.REDIS_SHOWTIME_ID);
        Long theaterId = safeParseLong((String) data.get(Constants.REDIS_THEATER_ID), Constants.REDIS_THEATER_ID);

        String voucherCode = (String) data.get(Constants.REDIS_VOUCHER_CODE);
        String idempotencyKey = (String) data.get(Constants.REDIS_IDEMPOTENCY_KEY);
        String price = (String) data.get(Constants.REDIS_PRICE);

        List<Long> seatIds = Collections.emptyList();
        try {
            String seatJson = (String) data.get(Constants.REDIS_SEAT_IDS);
            if (seatJson != null) {
                seatIds = mapper.readValue(seatJson, new TypeReference<>() {
                });
            }
        } catch (JsonProcessingException ex) {
            log.error("Error parsing seat IDs from Redis", ex);
            throw new RedisStorageException(ErrorCode.INVALID_REDIS_DATA.format());
        }
        Map<Long, BigDecimal> seatPrices = null;
        try {
            String priceJson = (String) data.get(Constants.REDIS_SEAT_PRICES);
            if (priceJson != null) {
                seatPrices = mapper.readValue(priceJson, new TypeReference<>() {
                });
            }
        } catch (JsonProcessingException ex) {
            log.warn("Error parsing seat prices from Redis for reservation {}, falling back to live prices",
                    reservationId);
        }
        return ReservationRedisDTO.builder()
                .id(reservationId)
                .userId(userId)
                .showtimeId(showtimeId)
                .theaterId(theaterId)
                .seatsIds(seatIds)
                .seatPrices(seatPrices)
                .voucherCode(voucherCode)
                .idempotencyKey(idempotencyKey)
                .price(price)
                .build();
    }

    public boolean tryAcquireProcessingLock(String reservationId) {
        return seatLockRedisService.tryAcquireProcessingLock(reservationId);
    }

    public void releaseProcessingLock(String reservationId) {
        seatLockRedisService.releaseProcessingLock(reservationId);
    }

    public List<Long> parseSeatIdsFromReservationData(Map<Object, Object> reservationData) {
        try {
            String currentSeatsJson = (String) reservationData.get(Constants.REDIS_SEAT_IDS);
            if (currentSeatsJson == null || currentSeatsJson.isEmpty()) {
                return Collections.emptyList();
            }
            return mapper.readValue(currentSeatsJson, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            log.error(e.getMessage());
            throw new RedisStorageException(ErrorCode.INVALID_REDIS_DATA.format());
        }
    }

    public void saveVoucher(ReservationRedisDTO data) {
        String key = RedisKeyHelper.reservationHoldKey(data.getId());
        Map<String, String> updates = new HashMap<>();

        if (data.getVoucherCode() != null) {
            updates.put(Constants.REDIS_VOUCHER_CODE, data.getVoucherCode());
        } else {
            redisService.deleteHashField(key, Constants.REDIS_VOUCHER_CODE);
        }

        try {
            updates.put(Constants.REDIS_SEAT_IDS, mapper.writeValueAsString(data.getSeatsIds()));
        } catch (JsonProcessingException e) {
            log.error("Serialize seat ids failed", e);
        }

        redisService.putHash(key, updates, HOLD_TIMEOUT);
        if (data.getSeatsIds() != null && !data.getSeatsIds().isEmpty()) {
            String ownerKey = RedisKeyHelper.reservationHoldKey(data.getId());
            for (Long seatId : data.getSeatsIds()) {
                refreshSeatLockIfOwner(seatId, ownerKey, HOLD_TIMEOUT);
            }
        }
        log.info("Updated Redis for reservation {}: Voucher={}, TTL Reset", data.getId(), data.getVoucherCode());
    }

    public List<SseDTO> getLockedSeatsByShowtime(Long showtimeId, List<Long> showtimeSeatIds) {
        return seatLockRedisService.getLockedSeatsByShowtime(showtimeId, showtimeSeatIds);
    }
}
