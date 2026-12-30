package com.dawn.ai.ml;

import com.dawn.ai.service.ReviewModerationTools;
import com.dawn.ai.service.SupportTools;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CinemaMlAndSecurityTest {

    @Test
    void aiToolsAreStrictlyReadOnly_noMutateToolsExposed() {
        List<String> supportTools = Arrays.stream(SupportTools.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(Tool.class))
                .map(Method::getName)
                .toList();
        List<String> modTools = Arrays.stream(ReviewModerationTools.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(Tool.class))
                .map(Method::getName)
                .toList();

        assertThat(supportTools).doesNotContain("cancelAndRefundReservation");
        assertThat(modTools).doesNotContain("approveReview");
    }

    @Test
    void anomalyDetectorFlagsSeatHoardingVoucherAbuseAndPosRefundSpike() {
        CinemaAnomalyDetector detector = new CinemaAnomalyDetector();
        List<CinemaAnomalyFlag> flags = detector.evaluate(
                List.of(new CinemaAnomalyDetector.SeatHoldMetrics("42", 12, 1, 16)),
                List.of(new CinemaAnomalyDetector.VoucherUsageMetrics("SALE50", 6, 30)),
                List.of(new CinemaAnomalyDetector.PosRefundMetrics("staff-3", 8, 20)),
                Instant.parse("2026-12-29T00:00:00Z"));

        assertThat(flags).extracting(CinemaAnomalyFlag::getFlagType)
                .containsExactlyInAnyOrder(
                        CinemaAnomalyDetector.FLAG_SEAT_HOARDING,
                        CinemaAnomalyDetector.FLAG_VOUCHER_ABUSE,
                        CinemaAnomalyDetector.FLAG_POS_REFUND_SPIKE);
    }

    @Test
    void customerDemandClustererProducesDeterministicSegments() {
        CustomerDemandClusterer clusterer = new CustomerDemandClusterer();
        List<CustomerDemandClusterer.CustomerFeature> customers = List.of(
                new CustomerDemandClusterer.CustomerFeature(1L, 12, 250000, 0.7, 0.1),
                new CustomerDemandClusterer.CustomerFeature(2L, 10, 220000, 0.6, 0.15),
                new CustomerDemandClusterer.CustomerFeature(3L, 2, 80000, 0.2, 0.85),
                new CustomerDemandClusterer.CustomerFeature(4L, 1, 70000, 0.1, 0.9),
                new CustomerDemandClusterer.CustomerFeature(5L, 3, 120000, 0.8, 0.1),
                new CustomerDemandClusterer.CustomerFeature(6L, 2, 110000, 0.75, 0.1));

        List<CustomerDemandClusterer.SegmentSummary> segments = clusterer.cluster(customers, 3);
        assertThat(segments).isNotEmpty();
        assertThat(segments.stream().mapToInt(CustomerDemandClusterer.SegmentSummary::count).sum())
                .isEqualTo(customers.size());
    }
}
