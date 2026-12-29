package com.dawn.booking.service;

import com.dawn.booking.model.ShowtimeWaitlist;
import com.dawn.booking.repository.ShowtimeWaitlistRepository;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.common.core.model.AuthenticatedUser;
import com.dawn.identity.api.IdentityModuleApi;
import com.dawn.identity.dto.response.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WaitlistServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-30T01:00:00Z");

    @Mock
    private ShowtimeWaitlistRepository waitlistRepository;
    @Mock
    private IdentityModuleApi identityApi;
    @Mock
    private CinemaModuleApi cinemaApi;
    @Mock
    private CatalogModuleApi catalogApi;
    @Mock
    private RabbitTemplate rabbitTemplate;

    private WaitlistService service;
    private AuthenticatedUser user;

    @BeforeEach
    void setUp() {
        service = new WaitlistService(
                waitlistRepository, identityApi, cinemaApi, catalogApi, rabbitTemplate, Clock.fixed(NOW, ZoneOffset.UTC));
        user = new AuthenticatedUser() {
            @Override
            public Long getId() {
                return 22L;
            }

            @Override
            public String getUsername() {
                return "minh";
            }
        };
    }

    @Test
    void join_clampsSeatCountAndSetsWaiting() {
        when(waitlistRepository.findByShowtimeIdAndUserId(101L, 22L)).thenReturn(Optional.empty());
        when(identityApi.findUserById(22L)).thenReturn(UserResponse.builder().email("minh@test.com").build());
        when(waitlistRepository.save(any(ShowtimeWaitlist.class))).thenAnswer(inv -> {
            ShowtimeWaitlist w = inv.getArgument(0);
            w.setId(1L);
            return w;
        });

        WaitlistService.WaitlistDto dto = service.join(101L, new WaitlistService.JoinRequest(99), user);

        assertThat(dto.seatCount()).isEqualTo(8);
        assertThat(dto.status()).isEqualTo("WAITING");
        assertThat(dto.email()).isEqualTo("minh@test.com");
    }

    @Test
    void notifyWaitingForShowtime_notifiesTopEntriesMatchingFreedSeats() {
        ShowtimeWaitlist first = ShowtimeWaitlist.builder()
                .id(1L).showtimeId(101L).userId(1L).email("a@test.com").seatCount(2).status("WAITING").build();
        ShowtimeWaitlist second = ShowtimeWaitlist.builder()
                .id(2L).showtimeId(101L).userId(2L).email("b@test.com").seatCount(2).status("WAITING").build();
        when(waitlistRepository.findByShowtimeIdAndStatusOrderByCreatedAtAsc(101L, "WAITING"))
                .thenReturn(List.of(first, second));

        int count = service.notifyWaitingForShowtime(101L, 2);

        assertThat(count).isEqualTo(1);
        assertThat(first.getStatus()).isEqualTo("NOTIFIED");
        assertThat(first.getNotifiedAt()).isEqualTo(NOW);
        assertThat(second.getStatus()).isEqualTo("WAITING");
    }
}
