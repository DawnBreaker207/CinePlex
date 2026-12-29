package com.dawn.ai.service;

import com.dawn.ai.ml.CinemaAnomalyFlag;
import com.dawn.ai.ml.CinemaAnomalyFlagRepository;
import com.dawn.ai.ml.CustomerDemandClusterer;
import com.dawn.common.core.dto.response.ResponsePage;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CinemaAnalyticsService {

    private final CinemaAnomalyFlagRepository flagRepository;
    private final CustomerDemandClusterer clusterer;

    @Transactional(readOnly = true)
    public ResponsePage<CinemaAnomalyFlag> listFlags(String status, Pageable pageable) {
        Page<CinemaAnomalyFlag> page = (status != null && !status.isBlank())
                ? flagRepository.findByStatusOrderByDetectedAtDesc(status.trim().toUpperCase(), pageable)
                : flagRepository.findAllByOrderByDetectedAtDesc(pageable);
        return ResponsePage.of(page);
    }

    public List<CustomerDemandClusterer.SegmentSummary> getSegments(int k) {
        return clusterer.cluster(List.of(), k);
    }
}
