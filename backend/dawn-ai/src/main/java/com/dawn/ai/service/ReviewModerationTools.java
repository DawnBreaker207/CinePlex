package com.dawn.ai.service;

import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.ReviewResponse;
import dev.langchain4j.agent.tool.Tool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Strictly READ-ONLY review moderation analysis tools.
 * Untrusted user comments are wrapped in <untrusted_data> delimiters to resist prompt injection.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ReviewModerationTools {

    private static final Set<String> SPAM_HINTS = Set.of(
            "http://", "https://", "trung thuong", "trúng thưởng", "click", "kiem tien",
            "kiếm tiền", "free money", "giveaway", "khuyen mai khung");

    // Word-boundary regex prevents false positives such as "nguoi", "admin", "success", "access".
    private static final Pattern TOXIC_PATTERN = Pattern.compile(
            "(?i)(?<!\\p{L})(?:fuck|shit|bitch|dm|dmm|cc|vl|vcl|ngu)(?!\\p{L})");

    private final CatalogModuleApi catalogApi;

    @Tool("List unmoderated reviews (newest first by id, up to 20). Comments are wrapped in <untrusted_data>.")
    public String getPendingReviews() {
        try {
            List<ReviewResponse> pending = catalogApi.findPendingReviews();
            if (pending == null || pending.isEmpty()) {
                return "No pending reviews.";
            }
            return pending.stream()
                    .sorted(Comparator.comparing(ReviewResponse::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                    .limit(20)
                    .map(r -> String.format("#%d movie=%d user=%d rating=%d: %s",
                            r.getId(), r.getMovieId(), r.getUserId(), r.getRating(),
                            wrapUntrusted(r.getComment())))
                    .collect(Collectors.joining("\n"));
        } catch (RuntimeException e) {
            log.error("Failed to list pending reviews", e);
            return "Could not fetch pending reviews.";
        }
    }

    @Tool("Analyze one review: sentiment from rating, spam score and toxic flag from keyword scan.")
    public String analyzeReview(Long reviewId) {
        try {
            return catalogApi.findReviewById(reviewId)
                    .map(this::analyze)
                    .orElse("Review not found: " + reviewId);
        } catch (RuntimeException e) {
            log.error("Failed to analyze review {}", reviewId, e);
            return "Could not analyze review: " + reviewId;
        }
    }

    @Tool("Suggest an admin reply draft for a review based on its sentiment.")
    public String suggestReviewReply(Long reviewId) {
        try {
            return catalogApi.findReviewById(reviewId).map(review -> {
                String sentiment = sentimentOf(review.getRating());
                return switch (sentiment) {
                    case "POSITIVE" -> "Cảm ơn bạn đã đánh giá " + review.getRating()
                            + "/5! CinePlex rất vui khi bạn hài lòng. Hẹn gặp lại ở suất chiếu tiếp theo.";
                    case "NEGATIVE" -> "CinePlex xin lỗi về trải nghiệm chưa tốt của bạn. "
                            + "Bạn vui lòng cho biết chi tiết để chúng tôi cải thiện. "
                            + "Tham khảo đơn hàng của bạn để hỗ trợ tốt nhất.";
                    default -> "Cảm ơn bạn đã đánh giá! Ý kiến của bạn giúp CinePlex cải thiện dịch vụ mỗi ngày.";
                };
            }).orElse("Review not found: " + reviewId);
        } catch (RuntimeException e) {
            log.error("Failed to suggest reply for review {}", reviewId, e);
            return "Could not suggest reply for review: " + reviewId;
        }
    }

    private String analyze(ReviewResponse review) {
        String text = review.getComment() == null ? "" : review.getComment().toLowerCase(Locale.ROOT);
        long spamHits = SPAM_HINTS.stream().filter(text::contains).count();
        boolean toxic = TOXIC_PATTERN.matcher(text).find();
        double spamScore = Math.min(1.0, spamHits * 0.5);
        return String.format("Review #%d: sentiment=%s, spam_score=%.1f, toxic_flag=%s",
                review.getId(), sentimentOf(review.getRating()), spamScore, toxic);
    }

    private String sentimentOf(Byte rating) {
        if (rating != null && rating >= 4) {
            return "POSITIVE";
        }
        if (rating != null && rating == 3) {
            return "NEUTRAL";
        }
        return "NEGATIVE";
    }

    static String wrapUntrusted(String raw) {
        if (raw == null || raw.isBlank()) {
            return "<untrusted_data></untrusted_data>";
        }
        String escaped = raw.replace("<", "&lt;").replace(">", "&gt;");
        return "<untrusted_data>" + escaped + "</untrusted_data>";
    }
}
