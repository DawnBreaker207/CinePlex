package com.dawn.ai.service;

import com.dawn.ai.ml.CinemaAnomalyFlag;
import com.dawn.ai.ml.CinemaAnomalyFlagRepository;
import com.dawn.ai.ml.CustomerDemandClusterer;
import com.dawn.common.core.dto.response.ResponsePage;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CinemaAnalyticsService {

    private final CinemaAnomalyFlagRepository flagRepository;
    private final CustomerDemandClusterer clusterer;
    private final JdbcClient jdbcClient;

    @Transactional(readOnly = true)
    public ResponsePage<CinemaAnomalyFlag> listFlags(String status, Pageable pageable) {
        Page<CinemaAnomalyFlag> page = (status != null && !status.isBlank())
                ? flagRepository.findByStatusOrderByDetectedAtDesc(status.trim().toUpperCase(), pageable)
                : flagRepository.findAllByOrderByDetectedAtDesc(pageable);
        return ResponsePage.of(page);
    }

    @Transactional(readOnly = true)
    public List<CustomerDemandClusterer.SegmentSummary> getSegments(int k) {
        List<CustomerDemandClusterer.CustomerFeature> features = jdbcClient.sql("""
                SELECT
                    r.user_id AS userId,
                    COUNT(r.id) AS bookings90d,
                    COALESCE(AVG(r.total_amount), 0) AS avgSpend,
                    COALESCE(AVG(CASE WHEN DAYOFWEEK(s.show_date) IN (1, 7) THEN 1.0 ELSE 0.0 END), 0) AS weekendShare,
                    COALESCE(AVG(CASE WHEN r.voucher_code IS NOT NULL AND r.voucher_code <> '' THEN 1.0 ELSE 0.0 END), 0) AS voucherShare
                FROM reservation r
                JOIN showtime s ON s.id = r.showtime_id
                WHERE r.status = 'CONFIRMED'
                  AND r.is_deleted = false
                  AND r.created_at >= DATE_SUB(NOW(), INTERVAL 90 DAY)
                GROUP BY r.user_id
                """)
                .query(CustomerDemandClusterer.CustomerFeature.class)
                .list();
        return clusterer.cluster(features, k);
    }
}
