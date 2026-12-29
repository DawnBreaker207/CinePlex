package com.dawn.catalog.policy;

import com.dawn.catalog.constant.DiscountType;
import com.dawn.catalog.model.Voucher;
import com.dawn.common.core.constant.VoucherStatus;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoucherDiscountPolicyTest {

    @Test
    void capsPercentageDiscountByMaxAndOrderTotal() {
        Voucher v = Voucher.builder()
                .discountType(DiscountType.PERCENT)
                .discountValue(new BigDecimal("50"))
                .maxDiscountAmount(new BigDecimal("40000"))
                .build();
        assertThat(VoucherDiscountPolicy.computeDiscount(v, new BigDecimal("200000")))
                .isEqualByComparingTo("40000");
        assertThat(VoucherDiscountPolicy.computeDiscount(v, new BigDecimal("30000")))
                .isEqualByComparingTo("15000");
    }

    @Test
    void rejectsExpiredOrInactiveVoucher() {
        Instant now = Instant.parse("2026-12-29T10:00:00Z");
        Voucher expired = Voucher.builder()
                .status(VoucherStatus.ACTIVE)
                .startAt(now.minusSeconds(3600))
                .endAt(now.minusSeconds(10))
                .build();
        assertThatThrownBy(() -> VoucherDiscountPolicy.validateBasicWindow(expired, now))
                .isInstanceOf(InvalidRequestException.class);
    }
}
