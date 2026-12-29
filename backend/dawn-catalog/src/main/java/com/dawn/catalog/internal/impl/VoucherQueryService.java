package com.dawn.catalog.internal.impl;

import com.dawn.catalog.dto.response.UserVoucherResponse;
import com.dawn.catalog.dto.response.VoucherCalculation;
import com.dawn.catalog.dto.response.VoucherResponse;
import com.dawn.catalog.helper.VoucherMappingHelper;
import com.dawn.catalog.model.UserVoucher;
import com.dawn.catalog.model.Voucher;
import com.dawn.catalog.policy.VoucherDiscountPolicy;
import com.dawn.catalog.repository.UserVoucherRepository;
import com.dawn.catalog.repository.VoucherRepository;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.UserVoucherStatus;
import com.dawn.common.core.constant.VoucherStatus;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only query and quote service for vouchers, separated from {@link VoucherServiceImpl} mutations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VoucherQueryService {

    private final VoucherRepository voucherRepository;
    private final UserVoucherRepository userVoucherRepository;
    private final Clock clock;

    public ResponsePage<VoucherResponse> getAll(Pageable pageable, boolean includeHidden) {
        if (!includeHidden) {
            return ResponsePage.of(voucherRepository
                    .findByStatusNotIn(List.of(VoucherStatus.ARCHIVED, VoucherStatus.PENDING_APPROVAL), pageable)
                    .map(VoucherMappingHelper::map));
        }
        return ResponsePage.of(voucherRepository.findAll(pageable).map(VoucherMappingHelper::map));
    }

    public VoucherResponse findByCode(String code) {
        Voucher voucher = voucherRepository
                .findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));
        return VoucherMappingHelper.map(voucher);
    }

    public VoucherCalculation calculate(String code, BigDecimal total, Long userId) {
        log.info("Calculate voucher with code: {} and total: {}", code, total);
        Voucher voucher = voucherRepository
                .findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));

        validateVoucher(voucher, total, userId);
        BigDecimal discountAmount = VoucherDiscountPolicy.computeDiscount(voucher, total);
        BigDecimal finalAmount = total.subtract(discountAmount).max(BigDecimal.ZERO);

        return VoucherCalculation
                .builder()
                .code(voucher.getCode())
                .originalAmount(total)
                .discountAmount(discountAmount)
                .finalAmount(finalAmount)
                .build();
    }

    public List<UserVoucherResponse> getUserVouchers(Long userId) {
        List<UserVoucher> userVouchers = userVoucherRepository.findByUserIdAndClaimedTrueOrderByClaimedAtDesc(userId);
        if (userVouchers.isEmpty()) {
            return List.of();
        }
        List<Long> voucherIds = userVouchers.stream()
                .map(UserVoucher::getVoucherId)
                .distinct()
                .toList();
        Map<Long, Voucher> vouchersById = new HashMap<>();
        voucherRepository.findAllById(voucherIds)
                .forEach(voucher -> vouchersById.put(voucher.getId(), voucher));

        return userVouchers.stream()
                .map(uv -> {
                    Voucher voucher = vouchersById.get(uv.getVoucherId());
                    if (voucher == null) {
                        throw new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format());
                    }
                    return VoucherMappingHelper.toUserVoucherResponse(uv, voucher);
                })
                .toList();
    }

    private void validateVoucher(Voucher voucher, BigDecimal value, Long userId) {
        Instant now = Instant.now(clock);
        VoucherDiscountPolicy.validateBasicWindow(voucher, now);
        boolean hasAvailableClaim = userVoucherRepository
                .findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                        userId, voucher.getCode(), UserVoucherStatus.AVAILABLE)
                .filter(uv -> uv.getExpiredAt() == null || uv.getExpiredAt().isAfter(now))
                .isPresent();
        if (voucher.getQuantityUsed() >= voucher.getQuantityTotal() && !hasAvailableClaim) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_OUT_OF_STOCK.format());
        }
        if (value.compareTo(voucher.getMinOrderValue()) < 0) {
            throw new InvalidRequestException(ErrorCode.MIN_ORDER_NOT_MET.format());
        }
    }
}
