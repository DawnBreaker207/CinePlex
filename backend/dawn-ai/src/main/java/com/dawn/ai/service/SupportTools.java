package com.dawn.ai.service;

import com.dawn.booking.api.BookingModuleApi;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.identity.api.IdentityModuleApi;
import com.dawn.identity.dto.response.UserResponse;
import com.dawn.payment.api.PaymentModuleApi;
import com.dawn.payment.dto.response.PaymentDetailDTO;
import dev.langchain4j.agent.tool.Tool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Strictly READ-ONLY support lookup tools for AI Admin Assistant.
 * Mutating actions (cancel/refund) are intentionally forbidden from AI tool execution.
 * PII (email, phone, address) is masked before leaving the backend toward external LLMs.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SupportTools {

    private final IdentityModuleApi identityApi;
    private final BookingModuleApi bookingApi;
    private final PaymentModuleApi paymentApi;

    @Tool("""
            Tìm kiếm người dùng theo email, username hoặc ID (chỉ ADMIN/OWNER có quyền).
            Thông tin nhạy cảm (PII) được che trước khi trả về.
            """)
    public String searchUsers(String keyword) {
        if (!isAdminOrOwner()) {
            return "Bạn không có quyền tra cứu danh sách người dùng (chỉ ADMIN/OWNER).";
        }
        if (keyword == null || keyword.isBlank()) {
            return "Vui lòng nhập từ khóa tìm kiếm (email, username hoặc ID).";
        }
        try {
            List<UserResponse> users = identityApi.searchUsers(keyword.trim());
            if (users == null || users.isEmpty()) {
                return "Không tìm thấy người dùng nào khớp với \"" + sanitize(keyword) + "\".";
            }
            return users.stream()
                    .limit(10)
                    .map(this::formatUserMasked)
                    .collect(Collectors.joining("\n---\n"));
        } catch (RuntimeException e) {
            log.error("AI searchUsers failed", e);
            return "Lỗi khi tra cứu người dùng. Vui lòng thử lại.";
        }
    }

    @Tool("""
            Xem chi tiết reservation (chỉ đọc).
            Trả về thông tin: trạng thái, suất chiếu, tiền, voucher và thanh toán.
            """)
    public String getReservationDetail(String reservationId) {
        if (reservationId == null || reservationId.isBlank()) {
            return "Vui lòng cung cấp mã reservation.";
        }
        try {
            var reservationOpt = bookingApi.findReservationDetailByCode(reservationId.trim());
            if (reservationOpt.isEmpty()) {
                return "Không tìm thấy reservation \"" + sanitize(reservationId) + "\".";
            }

            var r = reservationOpt.orElseThrow();
            var paymentOpt = paymentApi.findPaymentByReservationId(reservationId.trim());

            StringBuilder sb = new StringBuilder();
            sb.append("**Reservation**: ").append(r.getReservationCode()).append("\n");
            sb.append("- **Trạng thái**: ").append(r.getReservationStatus()).append("\n");
            sb.append("- **User ID**: ").append(r.getUserId()).append("\n");
            sb.append("- **Suất chiếu ID**: ").append(r.getShowtimeId()).append("\n");
            sb.append("- **Tổng tiền**: ").append(r.getTotalAmount()).append(" VNĐ\n");

            if (r.getVoucherCode() != null) {
                sb.append("- **Voucher**: ").append(r.getVoucherCode()).append("\n");
                sb.append("- **Giảm giá**: ").append(r.getDiscountAmount()).append(" VNĐ\n");
                sb.append("- **Tiền gốc**: ").append(r.getOriginalAmount()).append(" VNĐ\n");
            }

            sb.append("- **Đã thanh toán**: ").append(Boolean.TRUE.equals(r.getIsPaid()) ? "Có" : "Chưa").append("\n");

            if (paymentOpt.isPresent()) {
                PaymentDetailDTO p = paymentOpt.orElseThrow();
                sb.append("- **Phương thức**: ").append(p.getMethod()).append("\n");
                sb.append("- **Trạng thái thanh toán**: ").append(p.getStatus()).append("\n");
            }

            return sb.toString();
        } catch (RuntimeException e) {
            log.error("AI getReservationDetail failed for {}", reservationId, e);
            return "Lỗi khi tra cứu thông tin vé. Vui lòng thử lại.";
        }
    }

    private boolean isAdminOrOwner() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities() != null) {
            boolean granted = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_OWNER".equals(a.getAuthority()));
            if (granted) {
                return true;
            }
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return currentUserId != null && identityApi.isOwner(currentUserId);
    }

    private String formatUserMasked(UserResponse user) {
        String roles = (user.getRole() == null || user.getRole().isEmpty())
                ? "N/A"
                : String.join(", ", user.getRole());
        String status = Boolean.TRUE.equals(user.getIsActive()) ? "Hoạt động" : "Ngừng hoạt động";
        return String.format("""
                        **User ID**: %d
                        - **Email**: %s
                        - **Username**: %s
                        - **Phone**: %s
                        - **Address**: %s
                        - **Vai trò**: %s
                        - **Trạng thái**: %s
                        """,
                user.getUserId(),
                maskEmail(user.getEmail()),
                maskUsername(user.getUsername()),
                maskPhone(user.getPhone()),
                user.getAddress() != null && !user.getAddress().isBlank() ? "[đã ẩn]" : "N/A",
                roles,
                status);
    }

    static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "N/A";
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = email.substring(0, at);
        String domain = email.substring(at);
        int keep = Math.min(2, local.length());
        return local.substring(0, keep) + "***" + domain;
    }

    static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return "N/A";
        }
        String trimmed = phone.trim();
        if (trimmed.length() <= 4) {
            return "****";
        }
        return "***" + trimmed.substring(trimmed.length() - 4);
    }

    private static String maskUsername(String username) {
        if (username == null || username.isBlank()) {
            return "N/A";
        }
        return username.length() <= 2 ? username.charAt(0) + "*" : username.substring(0, 2) + "***";
    }

    private static String sanitize(String input) {
        return input == null ? "" : input.replaceAll("[<>]", "");
    }
}
