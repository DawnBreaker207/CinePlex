package com.dawn.catalog.policy;

import com.dawn.catalog.constant.DiscountType;
import com.dawn.catalog.model.Voucher;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.VoucherStatus;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Pure, zero-I/O voucher validation and discount calculation policy (SRP/DRY).
 */
public final class VoucherDiscountPolicy {

    private VoucherDiscountPolicy() {
    }

    public static void validateBasicWindow(Voucher voucher, Instant now) {
        if (voucher.getStatus() != VoucherStatus.ACTIVE) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_INACTIVE.format());
        }
        if (now.isBefore(voucher.getStartAt())) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_NOT_STARTED.format());
        }
        if (now.isAfter(voucher.getEndAt())) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_EXPIRED.format());
        }
    }

    public static BigDecimal computeDiscount(Voucher voucher, BigDecimal orderTotal) {
        BigDecimal discount;
        if (voucher.getDiscountType() == DiscountType.FIXED) {
            discount = voucher.getDiscountValue();
        } else {
            discount = orderTotal
                    .multiply(voucher.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
            if (voucher.getMaxDiscountAmount() != null) {
                discount = discount.min(voucher.getMaxDiscountAmount());
            }
        }
        return discount.min(orderTotal);
    }
}
