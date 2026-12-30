package com.dawn.booking.service;

import com.dawn.booking.model.ShowtimeWaitlist;
import com.dawn.booking.repository.ShowtimeWaitlistRepository;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.dto.event.WaitlistSeatAvailableEvent;
import com.dawn.common.core.model.AuthenticatedUser;
import com.dawn.common.core.utils.AfterCommit;
import com.dawn.identity.api.IdentityModuleApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class WaitlistService {

    private static final DateTimeFormatter SHOWTIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ShowtimeWaitlistRepository waitlistRepository;
    private final IdentityModuleApi identityApi;
    private final CinemaModuleApi cinemaApi;
    private final CatalogModuleApi catalogApi;
    private final RabbitTemplate rabbitTemplate;
    private final Clock clock;

    public record WaitlistDto(Long id, Long showtimeId, Long userId, String email, int seatCount, String status, Instant notifiedAt, Instant createdAt) {}
    public record JoinRequest(int seatCount) {}

    @Transactional
    public WaitlistDto join(Long showtimeId, JoinRequest request, AuthenticatedUser user) {
        int count = Math.max(1, Math.min(8, request != null ? request.seatCount() : 1));
        ShowtimeWaitlist entry = waitlistRepository.findByShowtimeIdAndUserId(showtimeId, user.getId())
                .orElseGet(() -> {
                    var profile = identityApi.findUserById(user.getId());
                    String email = profile != null && profile.getEmail() != null ? profile.getEmail() : user.getUsername();
                    return ShowtimeWaitlist.builder()
                            .showtimeId(showtimeId)
                            .userId(user.getId())
                            .email(email)
                            .build();
                });
        entry.setSeatCount(count);
        entry.setStatus("WAITING");
        entry.setNotifiedAt(null);
        return toDto(waitlistRepository.save(entry));
    }

    @Transactional
    public void leave(Long showtimeId, AuthenticatedUser user) {
        waitlistRepository.findByShowtimeIdAndUserId(showtimeId, user.getId()).ifPresent(entry -> {
            entry.setStatus("CANCELED");
            waitlistRepository.save(entry);
        });
    }

    @Transactional(readOnly = true)
    public List<WaitlistDto> listMine(Long userId) {
        return waitlistRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(w -> !"CANCELED".equals(w.getStatus()))
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WaitlistDto> listByShowtime(Long showtimeId) {
        return waitlistRepository.findByShowtimeIdAndStatusOrderByCreatedAtAsc(showtimeId, "WAITING").stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public int notifyWaitingForShowtime(Long showtimeId, int freedSeats) {
        List<ShowtimeWaitlist> waiting = waitlistRepository.findByShowtimeIdAndStatusOrderByCreatedAtAsc(showtimeId, "WAITING");
        if (waiting.isEmpty()) return 0;

        int capacity = Math.max(1, freedSeats);
        int covered = 0;
        List<ShowtimeWaitlist> selected = new ArrayList<>();
        for (ShowtimeWaitlist entry : waiting) {
            selected.add(entry);
            covered += Math.max(1, entry.getSeatCount() == null ? 1 : entry.getSeatCount());
            if (covered >= capacity) {
                break;
            }
        }

        String movieTitle = "CinePlex";
        String showtimeInfo = "Suất #" + showtimeId;
        try {
            var showtime = cinemaApi.findShowtimeById(showtimeId);
            if (showtime != null) {
                if (showtime.getShowDate() != null && showtime.getShowTime() != null) {
                    showtimeInfo = LocalDateTime.of(showtime.getShowDate(), showtime.getShowTime()).format(SHOWTIME_FMT);
                }
                if (showtime.getMovieId() != null) {
                    var movie = catalogApi.findMovieById(showtime.getMovieId());
                    if (movie != null && movie.getTitle() != null) {
                        movieTitle = movie.getTitle();
                    }
                }
            }
        } catch (RuntimeException e) {
            log.warn("[Waitlist] Could not resolve showtime metadata for {}: {}", showtimeId, e.getMessage());
        }

        Instant now = Instant.now(clock);
        List<WaitlistSeatAvailableEvent> events = new ArrayList<>(selected.size());
        for (ShowtimeWaitlist entry : selected) {
            entry.setStatus("NOTIFIED");
            entry.setNotifiedAt(now);
            waitlistRepository.save(entry);
            if (entry.getEmail() != null && entry.getEmail().contains("@")) {
                events.add(WaitlistSeatAvailableEvent.builder()
                        .waitlistId(entry.getId())
                        .to(entry.getEmail())
                        .showtimeId(showtimeId)
                        .movieTitle(movieTitle)
                        .showtimeInfo(showtimeInfo)
                        .seatsFreed(capacity)
                        .build());
            }
        }

        if (!events.isEmpty()) {
            AfterCommit.run("waitlist-notify-" + showtimeId, () -> {
                for (WaitlistSeatAvailableEvent ev : events) {
                    try {
                        rabbitTemplate.convertAndSend(
                                RabbitMQConstants.EXCHANGE_NOTIFICATION,
                                RabbitMQConstants.RK_NOTIFICATION_WAITLIST_AVAILABLE,
                                ev);
                    } catch (RuntimeException e) {
                        log.warn("[Waitlist] Failed to enqueue notification for entry {}: {}", ev.waitlistId(), e.getMessage());
                    }
                }
            });
        }
        return selected.size();
    }

    private WaitlistDto toDto(ShowtimeWaitlist w) {
        return new WaitlistDto(w.getId(), w.getShowtimeId(), w.getUserId(), w.getEmail(),
                w.getSeatCount(), w.getStatus(), w.getNotifiedAt(), w.getCreatedAt());
    }
}
