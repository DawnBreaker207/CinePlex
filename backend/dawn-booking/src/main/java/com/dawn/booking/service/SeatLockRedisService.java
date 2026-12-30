package com.dawn.booking.service;

import com.dawn.booking.dto.response.SseDTO;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.SeatUnavailableException;
import com.dawn.common.infra.redis.RedisKeyHelper;
import com.dawn.common.infra.redis.service.RedisPublisher;
import com.dawn.common.infra.redis.service.RedisService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class SeatLockRedisService {

    static Duration HOLD_TIMEOUT = Duration.ofMinutes(Constants.RESERVATION_HOLD_MINUTES);

    RedisService redisService;
    RedisPublisher redisPublisher;

    public Boolean lockSeat(Long seatId, String ownerKey, Duration ttl) {
        return redisService.setIfAbsent(RedisKeyHelper.seatLockKey(seatId), ownerKey, ttl);
    }

    public String getSeatOwner(Long seatId) {
        Object val = redisService.get(RedisKeyHelper.seatLockKey(seatId));
        return val != null ? String.valueOf(val) : null;
    }

    public void refreshSeatLockIfOwner(Long seatId, String ownerKey, Duration ttl) {
        String key = RedisKeyHelper.seatLockKey(seatId);
        String current = getSeatOwner(seatId);
        if (current != null && (current.equals(ownerKey) || current.startsWith(ownerKey + ":"))) {
            redisService.expire(key, ttl);
        }
    }

    public Boolean deleteSeatLockIfOwner(Long seatId, String expectedOwner) {
        String key = RedisKeyHelper.seatLockKey(seatId);
        return redisService.releaseLock(key, expectedOwner);
    }

    public void publishSeatEvent(Long showtimeId, Map<String, Object> event) {
        String channel = RedisKeyHelper.showtimeChannel(showtimeId);
        redisPublisher.publish(channel, event);
        log.info("Successfully publish event {} to channel {}", event.get("event"), channel);
    }

    public List<Long> acquireSeatLock(List<Long> seatIds, List<SeatResponse> seats, String redisKey) {
        List<String> keys = seatIds
                .stream()
                .map(RedisKeyHelper::seatLockKey)
                .toList();

        List<Object> result = redisService.lockMulti(keys, redisKey, HOLD_TIMEOUT);

        if (result == null || result.isEmpty() || result.getFirst() == null) {
            log.error("Lua script returned null or empty result for reservation {}", redisKey);
            throw new SeatUnavailableException(ErrorCode.FAILED_SEAT_LOCK.format());
        }

        Long status = Long.parseLong(result.getFirst().toString());
        if (status == 1) {
            log.info("Successfully locked {} seats for reservation {}", seatIds.size(), redisKey);
            return seatIds;
        }

        String failedKey = result.size() > 1 && result.get(1) != null ? result.get(1).toString() : "unknown";
        String currentOwner = result.size() > 2 && result.get(2) != null ? result.get(2).toString() : "unknown";

        String failedSeatIdStr = failedKey.contains(":") ? failedKey.substring(failedKey.lastIndexOf(":") + 1) : failedKey;
        Long parsedSeatId = null;
        try {
            parsedSeatId = Long.parseLong(failedSeatIdStr);
        } catch (NumberFormatException e) {
            log.warn("Could not parse failedSeatId from key: {}", failedKey);
        }
        final Long failedSeatId = parsedSeatId;
        String seatNumber = failedSeatId != null
                ? seats.stream()
                        .filter(s -> s.getId().equals(failedSeatId))
                        .findFirst()
                        .map(SeatResponse::getSeatNumber)
                        .orElse(failedSeatIdStr)
                : failedSeatIdStr;

        log.warn("Bulk lock failed! Seat {} ({}) is held by {}", failedSeatId, seatNumber, currentOwner);
        throw new SeatUnavailableException(ErrorCode.SEAT_HELD_BY_ANOTHER.format(seatNumber));
    }

    public void validateSeatLocks(String reservationId, List<Long> seatIds) {
        String redisKey = RedisKeyHelper.reservationHoldKey(reservationId);
        List<Long> expiredLocks = new ArrayList<>();
        List<Long> stolenLocks = new ArrayList<>();

        List<String> keys = seatIds.stream().map(RedisKeyHelper::seatLockKey).toList();
        List<Object> owners = redisService.multiGet(keys);

        for (int i = 0; i < seatIds.size(); i++) {
            Long seatId = seatIds.get(i);
            Object lockOwner = owners.get(i);

            if (lockOwner == null) {
                expiredLocks.add(seatId);
                log.warn("Lock expired for seat {} in reservation {}", seatId, reservationId);
            } else {
                String lockOwnerStr = lockOwner.toString();
                // Lock value is now a fencing token "<owner>:<epoch>", compare against the base key
                if (!lockOwnerStr.equals(redisKey) && !lockOwnerStr.startsWith(redisKey + ":")) {
                    stolenLocks.add(seatId);
                    log.warn("Lock stolen for seat {} in reservation {}, Current owner: {}",
                            seatId, reservationId, lockOwner);
                }
            }
        }

        if (!expiredLocks.isEmpty() || !stolenLocks.isEmpty()) {
            StringBuilder errorMsg = new StringBuilder("Cannot confirm reservation. ");
            if (!expiredLocks.isEmpty()) {
                errorMsg.append("Your hold on seats ").append(expiredLocks).append(" has expired. ");
            }
            if (!stolenLocks.isEmpty()) {
                errorMsg.append("Seats ").append(stolenLocks).append(" have been taken by other users. ");
            }
            errorMsg.append("Please select seat again");

            log.error("Reservation {} confirmation failed. Expired: {}, Stolen: {}",
                    reservationId, expiredLocks, stolenLocks);
            throw new SeatUnavailableException(errorMsg.toString());
        }
    }

    public void deleteSeatLocks(List<Long> seatIds, String reservationId) {
        String redisKey = RedisKeyHelper.reservationHoldKey(reservationId);
        for (Long seatId : seatIds) {
            deleteSeatLockIfOwner(seatId, redisKey);
        }
    }

    public boolean tryAcquireProcessingLock(String reservationId) {
        return redisService.setIfAbsent("processing:" + reservationId, reservationId,
                Duration.ofSeconds(Constants.PROCESSING_LOCK_TTL_SECONDS));
    }

    public void releaseProcessingLock(String reservationId) {
        redisService.delete("processing:" + reservationId);
    }

    public List<SseDTO> getLockedSeatsByShowtime(Long showtimeId, List<Long> showtimeSeatIds) {
        if (showtimeId == null) {
            return Collections.emptyList();
        }
        List<String> keys = showtimeSeatIds.stream().map(RedisKeyHelper::seatLockKey).toList();
        List<Object> values = redisService.multiGet(keys);
        List<SseDTO> seatState = new ArrayList<>();

        for (int i = 0; i < keys.size(); i++) {
            Object value = values.get(i);
            if (value != null) {
                Long seatId = showtimeSeatIds.get(i);
                String reservationKey = value.toString();
                // Strip optional fencing epoch suffix, then extract the reservation id after the last ":"
                int lastColon = reservationKey.lastIndexOf(":");
                if (lastColon >= 0 && reservationKey.substring(lastColon + 1).chars().allMatch(Character::isDigit)) {
                    reservationKey = reservationKey.substring(0, lastColon);
                }
                String reservationId = reservationKey.substring(reservationKey.lastIndexOf(":") + 1);
                seatState.add(SseDTO.builder().seatId(seatId).reservationId(reservationId).build());
            }
        }
        return seatState;
    }
}
