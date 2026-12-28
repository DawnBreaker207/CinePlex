package com.dawn.booking.controller;

import com.dawn.booking.api.BookingModuleApi;
import com.dawn.booking.dto.request.ReservationUserRequest;
import com.dawn.booking.service.CheckInService;
import com.dawn.booking.service.CounterSaleService;
import com.dawn.booking.service.ReservationLifecycleService;
import com.dawn.booking.service.ReservationQueryService;
import com.dawn.booking.service.SeatHoldService;
import com.dawn.booking.service.VoucherApplicationService;
import com.dawn.common.infra.security.SecurityPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReservationController")
class ReservationControllerTest {

    @Mock
    ReservationQueryService queryService;
    @Mock
    ReservationLifecycleService lifecycleService;
    @Mock
    CheckInService checkInService;
    @Mock
    CounterSaleService counterSaleService;
    @Mock
    SeatHoldService seatHoldService;
    @Mock
    VoucherApplicationService voucherApplicationService;
    @Mock
    BookingModuleApi bookingApi;
    @Mock
    SecurityPolicy securityPolicy;

    @InjectMocks
    ReservationController controller;

    @Nested
    @DisplayName("getAllByUser")
    class GetAllByUser {

        @Test
        @DisplayName("userId param overridden by authenticated user")
        void userIdOverriddenByPrincipal() {
            ReservationUserRequest request = new ReservationUserRequest();
            request.setUserId(999L);
            when(securityPolicy.requireAuthenticated()).thenReturn(7L);

            controller.getAllByUser(request, Pageable.unpaged());

            org.assertj.core.api.Assertions.assertThat(request.getUserId()).isEqualTo(7L);
            verify(queryService).findByUser(any(), any());
        }
    }
}
