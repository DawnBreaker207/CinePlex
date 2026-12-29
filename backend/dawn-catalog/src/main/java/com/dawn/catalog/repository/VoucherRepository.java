package com.dawn.catalog.repository;

import com.dawn.catalog.model.Voucher;
import com.dawn.common.core.constant.VoucherStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface VoucherRepository extends JpaRepository<Voucher, Long> {

    @Override
    Page<Voucher> findAll(Pageable pageable);

    Page<Voucher> findByStatusNotIn(Collection<VoucherStatus> statuses, Pageable pageable);

    Optional<Voucher> findByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Voucher v WHERE v.code = :code")
    Optional<Voucher> findByCodeForUpdate(@Param("code") String code);

    @Modifying
    @Query("""
            UPDATE Voucher v SET v.quantityUsed = v.quantityUsed + 1
            WHERE v.code = :code
            AND v.status = 'ACTIVE'
            AND v.quantityUsed < v.quantityTotal
            AND :now BETWEEN v.startAt AND v.endAt
            """)
    int useVoucher(@Param("code") String code, @Param("now") Instant now);

    @Modifying
    @Query(value = """
            UPDATE vouchers
            SET quantity_used = quantity_used - 1,
                status = CASE WHEN status = 'EXHAUSTED' AND start_at <= :now AND end_at >= :now
                    THEN 'ACTIVE' ELSE status END
            WHERE code = :code AND quantity_used > 0
            """, nativeQuery = true)
    int releaseVoucher(@Param("code") String code, @Param("now") Instant now);

    @Query("""
            SELECT COUNT(uv) FROM UserVoucher uv
            WHERE uv.userId = :userId AND uv.voucherId = :voucherId AND uv.status = 'AVAILABLE'
            """)
    long countActiveByUserIdAndVoucherId(@Param("userId") Long userId, @Param("voucherId") Long voucherId);
    List<Voucher> findByCampaignId(Long campaignId);
}
