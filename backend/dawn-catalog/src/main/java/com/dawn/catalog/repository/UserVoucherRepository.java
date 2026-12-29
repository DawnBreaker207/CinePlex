package com.dawn.catalog.repository;

import com.dawn.catalog.model.UserVoucher;
import com.dawn.common.core.constant.UserVoucherStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserVoucherRepository extends JpaRepository<UserVoucher, Long> {
    List<UserVoucher> findByUserId(Long userId);

    List<UserVoucher> findByUserIdAndStatus(Long userId, UserVoucherStatus status);

    Optional<UserVoucher> findByUserIdAndCodeAndStatus(Long userId, String code, UserVoucherStatus status);

    // A user may hold several claims of one code (maxPerUser > 1): always pick a single row.
    Optional<UserVoucher> findFirstByUserIdAndCodeAndClaimedTrueAndStatusOrderByClaimedAtAsc(
            Long userId, String code, UserVoucherStatus status);

    Optional<UserVoucher> findFirstByUserIdAndCodeAndReservationIdAndStatus(Long userId, String code, String reservationId, UserVoucherStatus status);

    long countByUserIdAndVoucherIdAndStatus(Long userId, Long voucherId, UserVoucherStatus status);

    long countByUserIdAndVoucherIdAndClaimedTrue(Long userId, Long voucherId);

    long countByUserIdAndVoucherIdAndClaimedFalseAndStatus(
            Long userId, Long voucherId, UserVoucherStatus status);

    List<UserVoucher> findByUserIdOrderByClaimedAtDesc(Long userId);

    List<UserVoucher> findByUserIdAndClaimedTrueOrderByClaimedAtDesc(Long userId);

    Optional<UserVoucher> findByUserIdAndCode(Long userId, String code);

    long countByUserIdAndVoucherId(Long userId, Long voucherId);

    long countByUserIdAndVoucherIdIn(Long userId, Collection<Long> voucherIds);

}
