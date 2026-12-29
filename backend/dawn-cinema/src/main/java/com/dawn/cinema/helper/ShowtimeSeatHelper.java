package com.dawn.cinema.helper;

import com.dawn.cinema.model.SeatInstance;
import com.dawn.cinema.model.SeatTemplate;
import com.dawn.cinema.model.Showtime;
import com.dawn.cinema.policy.ShowtimeSchedulePolicy;
import com.dawn.cinema.repository.SeatInstanceRepository;
import com.dawn.cinema.repository.SeatTemplateRepository;
import com.dawn.cinema.service.PricingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class ShowtimeSeatHelper {

    private final SeatTemplateRepository seatTemplateRepository;
    private final SeatInstanceRepository seatInstanceRepository;
    private final PricingService pricingService;

    public void createSeatInstances(Showtime showtime) {
        List<SeatTemplate> templates = seatTemplateRepository.findByRoomIdAndIsActiveTrue(showtime.getRoomId());
        List<SeatInstance> instances = ShowtimeSchedulePolicy.buildSeatInstances(showtime, templates);
        try {
            Map<String, BigDecimal> dynamicPrices = pricingService.quotePricesForDateTime(
                    showtime.getShowDate(), showtime.getShowTime());
            Map<Long, String> seatTypeByTemplate = templates.stream()
                    .collect(Collectors.toMap(SeatTemplate::getId, SeatTemplate::getSeatType, (a, b) -> a));
            for (SeatInstance si : instances) {
                String type = seatTypeByTemplate.getOrDefault(si.getSeatTemplateId(), "NORMAL");
                BigDecimal price = dynamicPrices.get(type);
                if (price != null) {
                    si.setPrice(price);
                }
            }
        } catch (RuntimeException ex) {
            log.warn("Dynamic pricing unavailable for new showtime {}, using fallback showtime prices: {}",
                    showtime.getId(), ex.getMessage());
        }
        seatInstanceRepository.saveAll(instances);
    }

    public void updatePricesForShowtime(Long showtimeId, BigDecimal price, BigDecimal vipPrice) {
        seatInstanceRepository.updatePricesForShowtime(showtimeId, price, vipPrice);
    }

    public void deleteByShowtimeId(Long showtimeId) {
        List<SeatInstance> seats = seatInstanceRepository.findAllByShowtimeId(showtimeId);
        if (seats != null && !seats.isEmpty()) {
            log.info("Deleting {} seats for showtime ID: {}", seats.size(), showtimeId);
            seatInstanceRepository.deleteAll(seats);
        }
    }
}
