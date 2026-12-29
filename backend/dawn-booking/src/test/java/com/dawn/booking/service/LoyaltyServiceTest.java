package com.dawn.booking.service;

import com.dawn.booking.model.LoyaltyAccount;
import com.dawn.booking.model.LoyaltyTransaction;
import com.dawn.booking.repository.LoyaltyAccountRepository;
import com.dawn.booking.repository.LoyaltyTransactionRepository;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.common.core.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoyaltyServiceTest {

    @Mock
    private LoyaltyAccountRepository accountRepository;
    @Mock
    private LoyaltyTransactionRepository txRepository;
    @Mock
    private CatalogModuleApi catalogApi;

    private LoyaltyService service;

    @BeforeEach
    void setUp() {
        service = new LoyaltyService(accountRepository, txRepository, catalogApi);
    }

    @Test
    void earnForReservation_creditsFlooredPointsOnce() {
        when(txRepository.existsByTxTypeAndReferenceCode("EARN", "CP-100")).thenReturn(false);
        when(accountRepository.findByUserId(10L)).thenReturn(Optional.of(
                LoyaltyAccount.builder().userId(10L).balance(50).lifetimeEarned(50).build()));

        service.earnForReservation(10L, new BigDecimal("195000"), "CP-100");

        ArgumentCaptor<LoyaltyAccount> accCaptor = ArgumentCaptor.forClass(LoyaltyAccount.class);
        verify(accountRepository).save(accCaptor.capture());
        assertThat(accCaptor.getValue().getBalance()).isEqualTo(69);
        assertThat(accCaptor.getValue().getLifetimeEarned()).isEqualTo(69);
        verify(txRepository).save(any(LoyaltyTransaction.class));
    }

    @Test
    void earnForReservation_skipsDuplicateReferenceCode() {
        when(txRepository.existsByTxTypeAndReferenceCode("EARN", "CP-100")).thenReturn(true);

        service.earnForReservation(10L, new BigDecimal("195000"), "CP-100");

        verify(accountRepository, never()).save(any());
        verify(txRepository, never()).save(any());
    }

    @Test
    void redeem_rejectsInvalidStepOrInsufficientBalance() {
        assertThatThrownBy(() -> service.redeem(10L, new LoyaltyService.RedeemRequest(50, null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.redeem(10L, new LoyaltyService.RedeemRequest(150, null)))
                .isInstanceOf(ApiException.class);

        when(accountRepository.findByUserId(10L)).thenReturn(Optional.of(
                LoyaltyAccount.builder().userId(10L).balance(80).lifetimeEarned(80).build()));
        assertThatThrownBy(() -> service.redeem(10L, new LoyaltyService.RedeemRequest(100, null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void redeem_deductsBalanceAndIssuesPersonalVoucher() {
        LoyaltyAccount acc = LoyaltyAccount.builder().userId(10L).balance(250).lifetimeEarned(250).build();
        when(accountRepository.findByUserId(10L)).thenReturn(Optional.of(acc));
        when(catalogApi.issuePersonalVoucher(10L, new BigDecimal("20000"), 30)).thenReturn("LOYALTY-AB12CD34");
        when(txRepository.findTop30ByUserIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());

        LoyaltyService.LoyaltySummary summary = service.redeem(10L, new LoyaltyService.RedeemRequest(200, "Đổi điểm"));

        assertThat(acc.getBalance()).isEqualTo(50);
        assertThat(summary.lastIssuedVoucherCode()).isEqualTo("LOYALTY-AB12CD34");
        verify(txRepository).save(any(LoyaltyTransaction.class));
    }
}
