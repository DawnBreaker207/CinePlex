package com.dawn.booking.service.impl;

import com.dawn.booking.combo.service.impl.ComboServiceImpl;

import com.dawn.booking.combo.dto.request.AdminComboRequest;
import com.dawn.booking.combo.dto.request.ReservationCombosRequest;
import com.dawn.booking.combo.dto.response.AdminComboResponse;
import com.dawn.booking.combo.dto.response.ReservationComboSummary;
import com.dawn.booking.exception.BookingException;
import com.dawn.booking.combo.model.Combo;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.combo.model.ReservationCombo;
import com.dawn.booking.combo.repository.ComboRepository;
import com.dawn.booking.combo.repository.ReservationComboRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.service.ReservationQueryService;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.exception.wrapper.ResourceAlreadyExistedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.infra.redis.service.TwoTierCache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ComboServiceImplTest {

    @Mock
    private ComboRepository comboRepository;
    @Mock
    private ReservationComboRepository reservationComboRepository;
    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private ReservationQueryService queryService;
    @Mock
    private TwoTierCache twoTierCache;

    @InjectMocks
    private ComboServiceImpl service;

    @Test
    void replaceForReservation_computesPricesStrictlyFromDatabase() {
        Reservation reservation = Reservation.builder()
                .id(10L)
                .reservationCode("CP-100")
                .userId(7L)
                .reservationStatus(ReservationStatus.PENDING)
                .build();
        Combo solo = Combo.builder().id(1L).code("COMBO-SOLO").name("Solo").price(new BigDecimal("79000.00")).build();
        ReservationCombo saved = ReservationCombo.builder()
                .id(100L)
                .reservationId(10L)
                .comboId(1L)
                .quantity(2)
                .unitPrice(new BigDecimal("79000.00"))
                .subtotal(new BigDecimal("158000.00"))
                .build();

        when(reservationRepository.findByReservationCode("CP-100")).thenReturn(Optional.of(reservation));
        when(comboRepository.findByIdInAndIsActiveTrue(List.of(1L))).thenReturn(List.of(solo));
        when(reservationComboRepository.findByReservationIdOrderByIdAsc(10L)).thenReturn(List.of(saved));
        when(comboRepository.findAllById(List.of(1L))).thenReturn(List.of(solo));

        ReservationComboSummary summary = service.replaceForReservation(
                "CP-100",
                7L,
                new ReservationCombosRequest(List.of(new ReservationCombosRequest.Item(1L, 2)))
        );

        assertThat(summary.comboAmount()).isEqualByComparingTo("158000.00");
        assertThat(reservation.getComboAmount()).isEqualByComparingTo("158000.00");
        assertThat(summary.items()).hasSize(1);
        verify(reservationComboRepository).deleteByReservationId(10L);
        verify(reservationRepository).save(any(Reservation.class));
    }

    @Test
    void replaceForReservation_rejectsNonPendingReservation() {
        Reservation confirmed = Reservation.builder()
                .id(11L)
                .reservationCode("CP-101")
                .userId(7L)
                .reservationStatus(ReservationStatus.CONFIRMED)
                .build();
        when(reservationRepository.findByReservationCode("CP-101")).thenReturn(Optional.of(confirmed));

        assertThatThrownBy(() -> service.replaceForReservation(
                "CP-101",
                7L,
                new ReservationCombosRequest(List.of(new ReservationCombosRequest.Item(1L, 1)))
        )).isInstanceOf(BookingException.class);
    }

    @Test
    void replaceForReservation_rejectsMissingOrInactiveCombo() {
        Reservation pending = Reservation.builder()
                .id(12L)
                .reservationCode("CP-102")
                .userId(7L)
                .reservationStatus(ReservationStatus.PENDING)
                .build();
        when(reservationRepository.findByReservationCode("CP-102")).thenReturn(Optional.of(pending));
        when(comboRepository.findByIdInAndIsActiveTrue(List.of(999L))).thenReturn(List.of());

        assertThatThrownBy(() -> service.replaceForReservation(
                "CP-102",
                7L,
                new ReservationCombosRequest(List.of(new ReservationCombosRequest.Item(999L, 1)))
        )).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void create_normalizesCodeAndPersists() {
        when(comboRepository.existsByCodeIgnoreCase("COMBO-VIP")).thenReturn(false);
        when(comboRepository.save(any(Combo.class))).thenAnswer(inv -> {
            Combo c = inv.getArgument(0);
            c.setId(5L);
            return c;
        });

        AdminComboResponse res = service.create(new AdminComboRequest(
                " combo-vip ", "Combo VIP", "2 bắp lớn + 2 nước", new BigDecimal("149000.00"), 2, true));

        assertThat(res.id()).isEqualTo(5L);
        assertThat(res.code()).isEqualTo("COMBO-VIP");
        assertThat(res.isActive()).isTrue();
    }

    @Test
    void create_rejectsDuplicateCode() {
        when(comboRepository.existsByCodeIgnoreCase("COMBO-SOLO")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new AdminComboRequest(
                "combo-solo", "Dup", null, new BigDecimal("79000.00"), 0, true)))
                .isInstanceOf(ResourceAlreadyExistedException.class);
    }

    @Test
    void updateStatus_softTogglesCombo() {
        Combo solo = Combo.builder().id(1L).code("SOLO").name("Solo").price(new BigDecimal("79000.00")).isActive(true).build();
        when(comboRepository.findById(1L)).thenReturn(Optional.of(solo));
        when(comboRepository.save(any(Combo.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminComboResponse res = service.updateStatus(1L, false);

        assertThat(res.isActive()).isFalse();
    }
}
