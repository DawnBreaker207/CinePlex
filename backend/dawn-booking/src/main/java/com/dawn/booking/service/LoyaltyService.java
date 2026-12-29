package com.dawn.booking.service;

import com.dawn.booking.model.LoyaltyAccount;
import com.dawn.booking.model.LoyaltyTransaction;
import com.dawn.booking.repository.LoyaltyAccountRepository;
import com.dawn.booking.repository.LoyaltyTransactionRepository;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.common.core.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LoyaltyService {

    // 1 point per 10,000 VND spent; 100 points = 10,000 VND personal voucher.
    private static final BigDecimal EARN_UNIT_VND = new BigDecimal("10000");
    private static final int REDEEM_STEP_POINTS = 100;
    private static final long REDEEM_UNIT_VND = 10_000L;
    private static final int VOUCHER_VALID_DAYS = 30;

    private final LoyaltyAccountRepository accountRepository;
    private final LoyaltyTransactionRepository txRepository;
    private final CatalogModuleApi catalogApi;

    public record LoyaltyTxDto(Long id, String txType, int points, String referenceCode, String description, Instant createdAt) {}
    public record LoyaltySummary(int balance, int lifetimeEarned, String tier, int nextTierPoints, String lastIssuedVoucherCode, List<LoyaltyTxDto> transactions) {}
    public record RedeemRequest(int points, String description) {}

    @Transactional(readOnly = true)
    public LoyaltySummary getSummary(Long userId) {
        return buildSummary(userId, null);
    }

    @Transactional
    public void earnForReservation(Long userId, BigDecimal amount, String reservationCode) {
        if (userId == null || amount == null || reservationCode == null) return;
        int pts = amount.divide(EARN_UNIT_VND, 0, RoundingMode.FLOOR).intValue();
        if (pts <= 0 || txRepository.existsByTxTypeAndReferenceCode("EARN", reservationCode)) return;

        LoyaltyAccount acc = accountRepository.findByUserId(userId)
                .orElseGet(() -> LoyaltyAccount.builder().userId(userId).balance(0).lifetimeEarned(0).build());
        acc.setBalance((acc.getBalance() == null ? 0 : acc.getBalance()) + pts);
        acc.setLifetimeEarned((acc.getLifetimeEarned() == null ? 0 : acc.getLifetimeEarned()) + pts);
        accountRepository.save(acc);

        txRepository.save(LoyaltyTransaction.builder()
                .userId(userId)
                .txType("EARN")
                .points(pts)
                .referenceCode(reservationCode)
                .description("Tích điểm từ đơn vé " + reservationCode)
                .build());
    }

    @Transactional
    public LoyaltySummary redeem(Long userId, RedeemRequest request) {
        int points = request.points();
        if (points < REDEEM_STEP_POINTS || points % REDEEM_STEP_POINTS != 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Số điểm đổi phải là bội số của 100 (tối thiểu 100 điểm).");
        }
        LoyaltyAccount acc = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Tài khoản chưa có điểm tích lũy."));
        if (acc.getBalance() < points) {
            throw new ApiException(HttpStatus.CONFLICT, "Số dư điểm không đủ.");
        }
        acc.setBalance(acc.getBalance() - points);
        accountRepository.save(acc);

        BigDecimal discount = BigDecimal.valueOf((points / (long) REDEEM_STEP_POINTS) * REDEEM_UNIT_VND);
        String voucherCode = catalogApi.issuePersonalVoucher(userId, discount, VOUCHER_VALID_DAYS);
        String desc = "Đổi " + points + " điểm -> Voucher " + voucherCode + " (-" + discount.toPlainString() + "đ)";

        txRepository.save(LoyaltyTransaction.builder()
                .userId(userId)
                .txType("REDEEM")
                .points(-points)
                .referenceCode(voucherCode)
                .description(desc)
                .build());
        return buildSummary(userId, voucherCode);
    }

    private LoyaltySummary buildSummary(Long userId, String issuedVoucherCode) {
        LoyaltyAccount acc = accountRepository.findByUserId(userId)
                .orElse(LoyaltyAccount.builder().userId(userId).balance(0).lifetimeEarned(0).build());
        int earned = acc.getLifetimeEarned() == null ? 0 : acc.getLifetimeEarned();
        String tier = earned >= 500 ? "GOLD" : earned >= 200 ? "SILVER" : "MEMBER";
        int next = earned >= 500 ? 0 : earned >= 200 ? 500 - earned : 200 - earned;
        List<LoyaltyTxDto> txs = txRepository.findTop30ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(t -> new LoyaltyTxDto(t.getId(), t.getTxType(), t.getPoints(), t.getReferenceCode(), t.getDescription(), t.getCreatedAt()))
                .toList();
        return new LoyaltySummary(
                acc.getBalance() == null ? 0 : acc.getBalance(),
                earned, tier, next, issuedVoucherCode, txs);
    }
}
