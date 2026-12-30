package com.dawn.catalog.service;

import com.dawn.catalog.dto.request.VoucherRequest;
import com.dawn.catalog.dto.response.UserVoucherResponse;
import com.dawn.catalog.dto.response.VoucherCalculation;
import com.dawn.catalog.dto.response.VoucherResponse;
import com.dawn.common.core.dto.response.ResponsePage;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;

public interface VoucherService {

    ResponsePage<VoucherResponse> getAll(Pageable pageable, boolean includeHidden);

    VoucherResponse findByCode(String code);

    VoucherResponse create(VoucherRequest req);

    VoucherResponse update(Long id, VoucherRequest req);

    VoucherResponse approveVoucher(Long id);

    void delete(Long id);

    /** Redeems the voucher for a booking; false when it can no longer be used. Never throws for business reasons. */
    boolean tryRedeem(String code, Long userId, String reservationCode);

    /**
     * Atomically validates and decrements stock for a walk-in box-office sale without attaching
     * a {@code UserVoucher} row to the cashier account.
     */
    VoucherCalculation redeemForCounter(String code, BigDecimal totalAmount);

    /** Issues a single-use personal fixed-discount voucher in the user's wallet (BL-08 loyalty redeem). */
    String issuePersonalVoucher(Long userId, BigDecimal fixedDiscount, int validDays);

    /** Undoes {@link #tryRedeem} for that booking (e.g. a confirmed booking that is canceled). */
    void releaseRedemption(String code, Long userId, String reservationCode);

    VoucherCalculation calculate(String code, BigDecimal total, Long userId);

    UserVoucherResponse claimVoucher(String code, Long userId);

    List<UserVoucherResponse> getUserVouchers(Long userId);
}
