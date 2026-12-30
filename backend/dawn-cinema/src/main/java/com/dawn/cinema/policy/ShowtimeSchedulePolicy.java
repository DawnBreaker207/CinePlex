package com.dawn.cinema.policy;

import com.dawn.cinema.model.SeatInstance;
import com.dawn.cinema.model.SeatTemplate;
import com.dawn.cinema.model.Showtime;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.SeatStatus;
import com.dawn.common.core.constant.ShowtimeStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * Pure, zero-I/O scheduling and pricing helpers extracted from ShowtimeServiceImpl (SRP).
 */
public final class ShowtimeSchedulePolicy {

    public static final int CLEANING_BUFFER_MINUTES = 15;
    public static final int FALLBACK_DURATION_MINUTES = 120;
    private static final BigDecimal DEFAULT_VIP_SURCHARGE = new BigDecimal("10000");

    private ShowtimeSchedulePolicy() {
    }

    public static boolean isBookableOnline(Showtime s, LocalDateTime now) {
        if (s == null
                || ShowtimeStatus.CANCELED.name().equals(s.getStatus())
                || s.getShowDate() == null
                || s.getShowTime() == null) {
            return false;
        }
        LocalDateTime cutoff = now.plusMinutes(Constants.ONLINE_BOOKING_CUTOFF_MINUTES);
        return LocalDateTime.of(s.getShowDate(), s.getShowTime()).isAfter(cutoff);
    }

    public static LocalTime calculateEndTime(LocalTime start, Integer durationMinutes) {
        int duration = durationMinutes != null ? durationMinutes : FALLBACK_DURATION_MINUTES;
        return start.plusMinutes(duration + CLEANING_BUFFER_MINUTES);
    }

    public static BigDecimal resolveVipPrice(BigDecimal basePrice, BigDecimal requestedVipPrice) {
        return requestedVipPrice != null ? requestedVipPrice : basePrice.add(DEFAULT_VIP_SURCHARGE);
    }

    public static boolean hasOverlap(
            LocalDate date,
            LocalTime start,
            Integer durationMinutes,
            Long excludeId,
            List<Showtime> existing,
            Map<Long, Integer> durationsByMovieId) {
        LocalDateTime newStart = LocalDateTime.of(date, start);
        LocalDateTime newEnd = newStart.plusMinutes(
                (durationMinutes != null ? durationMinutes : FALLBACK_DURATION_MINUTES) + CLEANING_BUFFER_MINUTES);
        for (Showtime s : existing) {
            if ((excludeId != null && excludeId.equals(s.getId()))
                    || s.getShowTime() == null
                    || ShowtimeStatus.CANCELED.name().equals(s.getStatus())) {
                continue;
            }
            LocalDateTime sStart = LocalDateTime.of(s.getShowDate(), s.getShowTime());
            Integer d = durationsByMovieId.get(s.getMovieId());
            LocalDateTime sEnd = sStart.plusMinutes(
                    (d != null ? d : FALLBACK_DURATION_MINUTES) + CLEANING_BUFFER_MINUTES);
            if (newStart.isBefore(sEnd) && sStart.isBefore(newEnd)) {
                return true;
            }
        }
        return false;
    }

    public static List<SeatInstance> buildSeatInstances(Showtime showtime, List<SeatTemplate> templates) {
        return templates.stream()
                .map(template -> (SeatInstance) SeatInstance.builder()
                        .showtimeId(showtime.getId())
                        .seatTemplateId(template.getId())
                        .status(SeatStatus.AVAILABLE.name())
                        .price("VIP".equals(template.getSeatType()) && showtime.getVipPrice() != null
                                ? showtime.getVipPrice()
                                : showtime.getPrice())
                        .build())
                .toList();
    }
}
