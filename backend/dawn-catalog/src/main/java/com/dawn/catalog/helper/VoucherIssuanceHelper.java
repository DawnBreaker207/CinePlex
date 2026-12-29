package com.dawn.catalog.helper;

import com.dawn.catalog.constant.DiscountType;
import com.dawn.catalog.constant.VoucherType;
import com.dawn.catalog.model.UserVoucher;
import com.dawn.catalog.model.Voucher;
import com.dawn.catalog.repository.UserVoucherRepository;
import com.dawn.catalog.repository.VoucherRepository;
import com.dawn.common.core.constant.UserVoucherStatus;
import com.dawn.common.core.constant.VoucherStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class VoucherIssuanceHelper {

    private final VoucherRepository voucherRepository;
    private final UserVoucherRepository userVoucherRepository;
    private final Clock clock;

    public String issuePersonalVoucher(Long userId, BigDecimal fixedDiscount, int validDays) {
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(Duration.ofDays(Math.max(1, validDays)));
        String code = "LOYALTY-" + UUID.randomUUID().toString().substring(0, 8)
                .toUpperCase(Locale.ROOT);
        Voucher voucher = voucherRepository.save(Voucher.builder()
                .name("Đổi điểm thưởng CinePlex")
                .code(code)
                .startAt(now)
                .endAt(expiresAt)
                .quantityTotal(1)
                .quantityUsed(1)
                .minOrderValue(BigDecimal.ZERO)
                .discountType(DiscountType.FIXED)
                .discountValue(fixedDiscount)
                .category(VoucherType.SYSTEM)
                .status(VoucherStatus.ACTIVE)
                .maxPerUser(1)
                .build());
        userVoucherRepository.save(UserVoucher.builder()
                .userId(userId)
                .voucherId(voucher.getId())
                .code(code)
                .claimed(true)
                .status(UserVoucherStatus.AVAILABLE)
                .claimedAt(now)
                .expiredAt(expiresAt)
                .build());
        return code;
    }

    public void releaseRedemption(String code, Long userId, String reservationCode) {
        Optional<UserVoucher> used = userVoucherRepository
                .findFirstByUserIdAndCodeAndReservationIdAndStatus(
                        userId, code, reservationCode, UserVoucherStatus.USED);
        if (used.isPresent()) {
            UserVoucher uv = used.orElseThrow();
            if (uv.isClaimed()) {
                uv.setStatus(UserVoucherStatus.AVAILABLE);
                uv.setUsedAt(null);
                uv.setReservationId(null);
                userVoucherRepository.save(uv);
            } else {
                userVoucherRepository.delete(uv);
                voucherRepository.releaseVoucher(code, Instant.now(clock));
            }
        } else {
            voucherRepository.releaseVoucher(code, Instant.now(clock));
        }
        log.info("Voucher {} redemption released for reservation {}", code, reservationCode);
    }
}
