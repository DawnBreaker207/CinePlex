package com.dawn.catalog.service.impl;

import com.dawn.catalog.constant.DiscountType;
import com.dawn.catalog.constant.VoucherType;
import com.dawn.catalog.dto.request.VoucherRequest;
import com.dawn.catalog.dto.response.UserVoucherResponse;
import com.dawn.catalog.dto.response.VoucherCalculation;
import com.dawn.catalog.dto.response.VoucherResponse;
import com.dawn.catalog.helper.VoucherMappingHelper;
import com.dawn.catalog.policy.VoucherDiscountPolicy;
import com.dawn.catalog.model.Campaign;
import com.dawn.catalog.model.UserVoucher;
import com.dawn.catalog.model.Voucher;
import com.dawn.catalog.repository.CampaignRepository;
import com.dawn.catalog.repository.UserVoucherRepository;
import com.dawn.catalog.repository.VoucherRepository;
import com.dawn.catalog.service.VoucherService;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.constant.PermissionKey;
import com.dawn.common.core.constant.UserVoucherStatus;
import com.dawn.common.core.constant.VoucherStatus;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.ResourceAlreadyExistedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.identity.service.PermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class VoucherServiceImpl implements VoucherService {

    private final VoucherRepository voucherRepository;
    private final UserVoucherRepository userVoucherRepository;
    private final CampaignRepository campaignRepository;
    private final Clock clock;

    private final PermissionService permissionService;
    private final VoucherQueryService voucherQueryService;

    private static final BigDecimal MAX_PERCENT_AUTO = new BigDecimal("50");
    private static final BigDecimal MAX_FIXED_AUTO = new BigDecimal("500000");

    @Override
    @Transactional(readOnly = true)
    public ResponsePage<VoucherResponse> getAll(Pageable pageable, boolean includeHidden) {
        return voucherQueryService.getAll(pageable, includeHidden);
    }

    @Override
    @Transactional(readOnly = true)
    public VoucherResponse findByCode(String code) {
        return voucherQueryService.findByCode(code);
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.VOUCHER_CREATE, entity = LogConstant.Entity.VOUCHER,
            metadata = "'code=' + #req.code")
    public VoucherResponse create(VoucherRequest req) {
        if (voucherRepository.findByCode(req.getCode()).isPresent()) {
            throw new ResourceAlreadyExistedException(ErrorCode.VOUCHER_ALREADY_EXISTED.format());
        }
        Voucher voucher = VoucherMappingHelper.map(req);
        voucher.setCreatedByAdminId(SecurityUtils.getCurrentUserId());
        if (needsApproval(voucher.getDiscountType(), voucher.getDiscountValue())) {
            voucher.setStatus(VoucherStatus.PENDING_APPROVAL);
        }
        return VoucherMappingHelper.map(voucherRepository.save(voucher));
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.VOUCHER_UPDATE, entity = LogConstant.Entity.VOUCHER,
            entityId = "#id", entityClass = Voucher.class, metadata = "'code=' + #req.code")
    public VoucherResponse update(Long id, VoucherRequest req) {
        Voucher existedVoucher = voucherRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));

        if (!existedVoucher.getCode().equals(req.getCode())
                && voucherRepository.findByCode(req.getCode()).isPresent()) {
            throw new ResourceAlreadyExistedException(ErrorCode.VOUCHER_ALREADY_EXISTED.format());
        }

        existedVoucher.setName(req.getName());
        existedVoucher.setCode(req.getCode());
        existedVoucher.setQuantityTotal(req.getQuantityTotal());
        existedVoucher.setDiscountType(req.getDiscountType());
        existedVoucher.setDiscountValue(req.getDiscountValue());
        existedVoucher.setMaxDiscountAmount(req.getMaxDiscountAmount());
        existedVoucher.setMinOrderValue(req.getMinOrderValue());
        existedVoucher.setStartAt(req.getStartAt());
        existedVoucher.setEndAt(req.getEndAt());
        existedVoucher.setCategory(req.getCategory());
        existedVoucher.setGroupRef(req.getGroupRef());
        existedVoucher.setConditions(req.getConditions());
        existedVoucher.setStatus(req.getStatus());
        existedVoucher.setMaxPerUser(req.getMaxPerUser());
        if (needsApproval(existedVoucher.getDiscountType(), existedVoucher.getDiscountValue())) {
            existedVoucher.setStatus(VoucherStatus.PENDING_APPROVAL);
        }

        return VoucherMappingHelper.map(voucherRepository.save(existedVoucher));
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.VOUCHER_UPDATE, entity = LogConstant.Entity.VOUCHER,
            entityId = "#id", metadata = "'approve'")
    public VoucherResponse approveVoucher(Long id) {
        Voucher voucher = voucherRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));
        if (voucher.getStatus() != VoucherStatus.PENDING_APPROVAL) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_NOT_PENDING);
        }
        Long approverId = SecurityUtils.getCurrentUserId();
        if (!permissionService.isOwner(approverId)
                && !permissionService.hasPermission(approverId, PermissionKey.PRICING)) {
            throw new PermissionDeniedException(ErrorCode.PERMISSION_NOT_ENOUGH);
        }
        if (voucher.getCreatedByAdminId() != null && voucher.getCreatedByAdminId().equals(approverId)) {
            throw new PermissionDeniedException(ErrorCode.VOUCHER_SELF_APPROVAL);
        }
        voucher.setStatus(VoucherStatus.ACTIVE);
        return VoucherMappingHelper.map(voucherRepository.save(voucher));
    }

    private boolean exceedsCampaignLimit(Voucher voucher, Long userId) {
        Long campaignId = voucher.getCampaignId();
        if (campaignId == null || userId == null) {
            return false;
        }
        // Pessimistic lock on parent campaign prevents concurrent claims/redemptions across
        // different vouchers in the same campaign from bypassing perUserLimit.
        Optional<Campaign> campaignOpt = campaignRepository.findByIdForUpdate(campaignId);
        if (campaignOpt.isEmpty() || campaignOpt.orElseThrow().getPerUserLimit() == null) {
            return false;
        }
        int limit = campaignOpt.orElseThrow().getPerUserLimit();
        List<Long> campaignVoucherIds = voucherRepository.findByCampaignId(campaignId).stream()
                .map(Voucher::getId)
                .toList();
        if (campaignVoucherIds.isEmpty()) {
            return false;
        }
        return userVoucherRepository.countByUserIdAndVoucherIdIn(userId, campaignVoucherIds) >= limit;
    }

    private boolean needsApproval(DiscountType type, BigDecimal value) {
        if (type == null || value == null) {
            return false;
        }
        return switch (type) {
            case PERCENT -> value.compareTo(MAX_PERCENT_AUTO) > 0;
            case FIXED -> value.compareTo(MAX_FIXED_AUTO) > 0;
        };
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.VOUCHER_DELETE, entity = LogConstant.Entity.VOUCHER,
            entityId = "#id", entityClass = Voucher.class)
    public void delete(Long id) {
        Voucher voucher = voucherRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));
        // Soft delete: user_voucher rows keep a valid FK, and validateVoucher already
        // rejects any non-ACTIVE status, so an archived voucher stops working immediately.
        voucher.setStatus(VoucherStatus.ARCHIVED);
        voucherRepository.save(voucher);
    }

    /*
     * Stock model: quantity_used counts units taken from the voucher's stock.
     *  - claim (wallet)       takes one unit up front, user_voucher = AVAILABLE
     *  - redeem, claimed      flips that user_voucher to USED; no extra unit (it was taken at claim)
     *  - redeem, not claimed  takes one unit conditionally (public code typed at checkout)
     *  - release              undoes exactly what redeem did, keyed by reservation code
     *
     * Both methods return/ignore instead of throwing on business outcomes: they run inside the
     * caller's booking transaction, and a thrown exception would mark that whole transaction
     * rollback-only even if the caller catches it.
     */
    @Override
    @Transactional
    public boolean tryRedeem(String code, Long userId, String reservationCode) {
        Instant now = Instant.now(clock);
        Optional<Voucher> maybeVoucher = voucherRepository.findByCodeForUpdate(code);
        if (maybeVoucher.isEmpty()) {
            return false;
        }
        Voucher voucher = maybeVoucher.orElseThrow();
        if (voucher.getStatus() != VoucherStatus.ACTIVE
                || now.isBefore(voucher.getStartAt())
                || now.isAfter(voucher.getEndAt())) {
            return false;
        }

        Optional<UserVoucher> claimed = userVoucherRepository
                .findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
                        userId, code, UserVoucherStatus.AVAILABLE)
                .filter(uv -> uv.getExpiredAt() == null || uv.getExpiredAt().isAfter(now));
        if (claimed.isPresent()) {
            UserVoucher uv = claimed.orElseThrow();
            uv.setStatus(UserVoucherStatus.USED);
            uv.setUsedAt(now);
            uv.setReservationId(reservationCode);
            userVoucherRepository.save(uv);
            log.info("Voucher {} redeemed from user {} wallet for reservation {}", code, userId, reservationCode);
            return true;
        }

        if (userVoucherRepository.countByUserIdAndVoucherIdAndClaimedFalseAndStatus(
                userId, voucher.getId(), UserVoucherStatus.USED) >= voucher.getMaxPerUser()) {
            return false;
        }
        if (exceedsCampaignLimit(voucher, userId)) {
            log.info("Voucher {} denied for user {}: campaign perUserLimit reached", code, userId);
            return false;
        }

        boolean taken = voucherRepository.useVoucher(code, now) > 0;
        if (taken) {
            userVoucherRepository.save(UserVoucher.builder()
                    .userId(userId)
                    .voucherId(voucher.getId())
                    .code(code)
                    .claimed(false)
                    .status(UserVoucherStatus.USED)
                    .claimedAt(now)
                    .usedAt(now)
                    .reservationId(reservationCode)
                    .expiredAt(voucher.getEndAt())
                    .build());
            log.info("Voucher {} redeemed from stock for reservation {}", code, reservationCode);
        } else {
            log.warn("Voucher {} could not be redeemed for reservation {} (inactive, expired or out of stock)",
                    code, reservationCode);
        }
        return taken;
    }

    @Override
    @Transactional
    public VoucherCalculation redeemForCounter(String code, BigDecimal totalAmount) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        Voucher voucher = voucherRepository.findByCodeForUpdate(normalized)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));
        Instant now = Instant.now(clock);
        validateVoucherBasic(voucher, now);
        if (voucher.getQuantityUsed() >= voucher.getQuantityTotal()) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_OUT_OF_STOCK.format());
        }
        if (totalAmount.compareTo(voucher.getMinOrderValue()) < 0) {
            throw new InvalidRequestException(ErrorCode.MIN_ORDER_NOT_MET.format());
        }
        if (voucher.getCampaignId() != null) {
            campaignRepository.findByIdForUpdate(voucher.getCampaignId()).ifPresent(c -> {
                if (c.getPerUserLimit() != null && c.getPerUserLimit() > 0) {
                    throw new InvalidRequestException(ErrorCode.VOUCHER_MAX_PER_USER.format());
                }
            });
        }
        int updated = voucherRepository.useVoucher(normalized, now);
        if (updated == 0) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_CONFLICT.format());
        }
        BigDecimal discountAmount = VoucherDiscountPolicy.computeDiscount(voucher, totalAmount);
        BigDecimal finalAmount = totalAmount.subtract(discountAmount).max(BigDecimal.ZERO);
        return VoucherCalculation.builder()
                .code(voucher.getCode())
                .originalAmount(totalAmount)
                .discountAmount(discountAmount)
                .finalAmount(finalAmount)
                .build();
    }

    @Override
    @Transactional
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

    @Override
    @Transactional
    public void releaseRedemption(String code, Long userId, String reservationCode) {
        Optional<UserVoucher> used = userVoucherRepository
                .findFirstByUserIdAndCodeAndReservationIdAndStatus(userId, code, reservationCode, UserVoucherStatus.USED);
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

    @Override
    @Transactional(readOnly = true)
    public VoucherCalculation calculate(String code, BigDecimal total, Long userId) {
        return voucherQueryService.calculate(code, total, userId);
    }

    @Override
    @Transactional
    public UserVoucherResponse claimVoucher(String code, Long userId) {
        log.info("Claiming voucher: {} for user: {}", code, userId);

        Voucher voucher = voucherRepository.findByCodeForUpdate(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));

        Instant now = Instant.now(clock);
        validateVoucherBasic(voucher, now);

        if (voucher.getQuantityUsed() >= voucher.getQuantityTotal()) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_OUT_OF_STOCK.format());
        }

        long claimed = userVoucherRepository.countByUserIdAndVoucherIdAndClaimedTrue(userId, voucher.getId());
        if (claimed >= voucher.getMaxPerUser()) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_MAX_PER_USER.format());
        }
        if (exceedsCampaignLimit(voucher, userId)) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_MAX_PER_USER.format());
        }

        int updated = voucherRepository.useVoucher(code, now);
        if (updated == 0) {
            throw new InvalidRequestException(ErrorCode.VOUCHER_CONFLICT.format());
        }

        UserVoucher uv = UserVoucher.builder()
                .userId(userId)
                .voucherId(voucher.getId())
                .code(voucher.getCode())
                .status(UserVoucherStatus.AVAILABLE)
                .claimedAt(now)
                .expiredAt(voucher.getEndAt())
                .build();

        userVoucherRepository.save(uv);
        log.info("User {} claimed voucher {} successfully", userId, code);

        return VoucherMappingHelper.toUserVoucherResponse(uv, voucher);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserVoucherResponse> getUserVouchers(Long userId) {
        return voucherQueryService.getUserVouchers(userId);
    }

    private void validateVoucherBasic(Voucher voucher, Instant now) {
        VoucherDiscountPolicy.validateBasicWindow(voucher, now);
    }
}
