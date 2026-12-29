package com.dawn.booking.service.impl;

import com.dawn.booking.combo.service.impl.ComboOrderServiceImpl;

import com.dawn.booking.combo.dto.request.CounterComboOrderRequest;
import com.dawn.booking.combo.dto.response.ComboOrderResponse;
import com.dawn.booking.combo.model.Combo;
import com.dawn.booking.combo.model.ComboOrder;
import com.dawn.booking.combo.repository.ComboOrderItemRepository;
import com.dawn.booking.combo.repository.ComboOrderRepository;
import com.dawn.booking.combo.repository.ComboRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.model.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ComboOrderServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-29T08:00:00Z");

    @Mock
    private ComboRepository comboRepository;
    @Mock
    private ComboOrderRepository orderRepository;
    @Mock
    private ComboOrderItemRepository itemRepository;
    @Mock
    private ReservationRepository reservationRepository;

    private ComboOrderServiceImpl service;
    private AuthenticatedUser staff;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new ComboOrderServiceImpl(comboRepository, orderRepository, itemRepository, reservationRepository, clock);
        staff = new AuthenticatedUser() {
            @Override
            public Long getId() {
                return 5L;
            }

            @Override
            public String getUsername() {
                return "staff01";
            }
        };
    }

    @Test
    void counterSell_createsCollectedOrderWithServerPrices() {
        Combo solo = Combo.builder().id(1L).code("SOLO").name("Combo Solo").price(new BigDecimal("79000.00")).isActive(true).build();
        when(comboRepository.findByIdInAndIsActiveTrue(List.of(1L))).thenReturn(List.of(solo));
        when(orderRepository.saveAndFlush(any(ComboOrder.class))).thenAnswer(inv -> {
            ComboOrder o = inv.getArgument(0);
            o.setId(42L);
            return o;
        });

        ComboOrderResponse res = service.counterSell(
                new CounterComboOrderRequest(List.of(new CounterComboOrderRequest.Item(1L, 2)), "cash", "Anh Minh", null),
                staff
        );

        assertThat(res.orderCode()).startsWith("CB-");
        assertThat(res.status()).isEqualTo("COLLECTED");
        assertThat(res.soldChannel()).isEqualTo("COUNTER");
        assertThat(res.payMethod()).isEqualTo("CASH");
        assertThat(res.totalAmount()).isEqualByComparingTo("158000.00");
        assertThat(res.collectedAt()).isEqualTo(NOW);
        assertThat(res.items()).hasSize(1);
        verify(itemRepository).saveAll(any());
    }

    @Test
    void counterSell_rejectsUnsupportedPayMethod() {
        assertThatThrownBy(() -> service.counterSell(
                new CounterComboOrderRequest(List.of(new CounterComboOrderRequest.Item(1L, 1)), "CRYPTO", null, null),
                staff
        )).isInstanceOf(ApiException.class);
    }

    @Test
    void counterSell_rejectsInactiveCombo() {
        when(comboRepository.findByIdInAndIsActiveTrue(List.of(99L))).thenReturn(List.of());
        assertThatThrownBy(() -> service.counterSell(
                new CounterComboOrderRequest(List.of(new CounterComboOrderRequest.Item(99L, 1)), "CASH", null, null),
                staff
        )).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void collect_rejectsAlreadyCollectedOrder() {
        ComboOrder collected = ComboOrder.builder()
                .id(10L).orderCode("CB-DONE").status(ComboOrder.Status.COLLECTED).build();
        when(orderRepository.markCollectedIfStatus("CB-DONE", ComboOrder.Status.CONFIRMED, ComboOrder.Status.COLLECTED, NOW, 5L))
                .thenReturn(0);
        when(orderRepository.findByOrderCode("CB-DONE")).thenReturn(Optional.of(collected));

        assertThatThrownBy(() -> service.collect("cb-done", staff))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void collect_marksConfirmedOrderCollected() {
        ComboOrder collected = ComboOrder.builder()
                .id(11L).orderCode("CB-WAIT").soldChannel(ComboOrder.SoldChannel.ONLINE)
                .status(ComboOrder.Status.COLLECTED).collectedAt(NOW).totalAmount(new BigDecimal("99000.00")).build();
        when(orderRepository.markCollectedIfStatus("CB-WAIT", ComboOrder.Status.CONFIRMED, ComboOrder.Status.COLLECTED, NOW, 5L))
                .thenReturn(1);
        when(orderRepository.findByOrderCode("CB-WAIT")).thenReturn(Optional.of(collected));
        when(itemRepository.findByComboOrderIdOrderByIdAsc(11L)).thenReturn(List.of());

        ComboOrderResponse res = service.collect("cb-wait", staff);

        assertThat(res.status()).isEqualTo("COLLECTED");
        assertThat(res.collectedAt()).isEqualTo(NOW);
    }
}
