package com.dawn.catalog.api;

import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.catalog.dto.response.ReviewResponse;
import com.dawn.catalog.dto.response.VoucherCalculation;
import com.dawn.common.core.dto.response.ResponsePage;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface CatalogModuleApi {

    List<MovieResponse> findMoviesByIds(List<Long> ids);

    MovieResponse findMovieById(Long id);

    ResponsePage<MovieResponse> findAllMovies(Pageable pageable);

    VoucherCalculation calculateVoucher(String code, BigDecimal totalAmount, Long userId);

    /**
     * Redeems a voucher for a confirmed booking. Returns false instead of throwing when the voucher
     * can no longer be used, so it is safe to call inside the booking transaction.
     */
    boolean tryRedeemVoucher(String code, Long userId, String reservationCode);

    /** Atomically validates and decrements stock for a walk-in counter sale (no cashier user_voucher row). */
    VoucherCalculation redeemVoucherForCounter(String code, BigDecimal totalAmount);

    /** Issues a single-use personal fixed-discount voucher claimed in the user's wallet (BL-08 loyalty redeem). */
    String issuePersonalVoucher(Long userId, BigDecimal fixedDiscount, int validDays);

    /** Undoes {@link #tryRedeemVoucher} for a booking that was confirmed and is now canceled. */
    void releaseVoucherRedemption(String code, Long userId, String reservationCode);

    List<ReviewResponse> findPendingReviews();

    Optional<ReviewResponse> findReviewById(Long reviewId);

    Optional<ReviewResponse> moderateReview(Long reviewId, boolean approve);
}
