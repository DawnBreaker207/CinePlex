package com.dawn.payment.controller;

import com.dawn.common.core.annotation.DistributedIdempotent;
import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.infra.security.SecurityPolicy;
import com.dawn.payment.dto.request.PaymentRequest;
import com.dawn.payment.dto.response.PaymentHandlerResponse;
import com.dawn.payment.dto.response.PaymentRefundDTO;
import com.dawn.payment.dto.response.PaymentResponse;
import com.dawn.payment.dto.response.PaymentTransactionDto;
import com.dawn.payment.handler.VietQrHandler;
import com.dawn.payment.service.PaymentHistoryService;
import com.dawn.payment.service.PaymentService;
import com.dawn.payment.utils.VNPayUtils;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/payment")
@Tag(name = "Payment", description = "Operations related to payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentHistoryService paymentHistoryService;
    private final VietQrHandler vietQrHandler;
    private final SecurityPolicy securityPolicy;

    @Value("${service.url.frontend}")
    private String frontendUrl;

    @PostMapping("/create")
    @PreAuthorize("isAuthenticated()")
    @DistributedIdempotent(prefix = "idemp:pay:", key = "#req.reservationId", ttlSeconds = 30, failClosed = true)
    public ResponseObject<PaymentResponse> createPayment(@RequestBody @Valid PaymentRequest req, HttpServletRequest request) {
        return ResponseObject.success(paymentService.createPayment(req, VNPayUtils.getIpAddress(request)));
    }

    @GetMapping("/callback/{provider}")
    public ResponseEntity<Void> callback(@PathVariable String provider, @RequestParam Map<String, String> params) {
        PaymentHandlerResponse result = paymentService.processCallback(provider, params);
        UriComponentsBuilder url = UriComponentsBuilder
                .fromUriString(frontendUrl)
                .path("/paymentResult");
        if (result.isSuccess()) {
            url.queryParam("status", "success");
            url.queryParam("reservationId", result.getReservationId());
        } else {
            url.queryParam("status", "failed");
            url.queryParam("reservationId", result.getReservationId());
        }
        return ResponseEntity
                .status(HttpStatus.FOUND)
                .location(url.build().toUri())
                .build();
    }

    @GetMapping("/vietqr/qr")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<Map<String, String>> vietQrCode(
            @RequestParam String txnRef,
            @RequestParam long amount) {
        String emvPayload = vietQrHandler.buildQrPayload(amount, txnRef);
        String qrDataUrl = vietQrHandler.renderQrBase64Png(emvPayload);
        return ResponseObject.success(Map.of("payload", emvPayload, "qrDataUrl", qrDataUrl));
    }

    @PostMapping("/callback/vietqr")
    public ResponseEntity<Map<String, Object>> vietQrWebhook(
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-Webhook-Nonce", required = false) String nonce,
            @RequestBody Map<String, Object> body) {
        Map<String, String> params = new HashMap<>();
        body.forEach((k, v) -> params.put(k, v == null ? "" : String.valueOf(v)));
        if (signature != null) params.put("signature", signature);
        if (timestamp != null) params.put("timestamp", timestamp);
        if (nonce != null) params.put("nonce", nonce);

        PaymentHandlerResponse result = paymentService.processCallback("VIETQR", params);
        HttpStatus status = result.isSuccess() ? HttpStatus.OK : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of(
                "success", result.isSuccess(),
                "reservationId", result.getReservationId() == null ? "" : result.getReservationId(),
                "message", result.getMessage() == null ? "" : result.getMessage()
        ));
    }

    @GetMapping("/me/transactions")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<List<PaymentTransactionDto>> myTransactions() {
        return ResponseObject.success(
                paymentHistoryService.listForUser(securityPolicy.requireAuthenticated()));
    }

    @PostMapping("/re-check/{provider}/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<String> reCheck(@PathVariable String provider, @PathVariable String id) {
        Boolean isPaid = paymentService.manualCheck(provider, id);
        return isPaid ? ResponseObject.success("PAID") : ResponseObject.success("PENDING");
    }

    @PostMapping("/refunds/{reservationId}/approve")
    @PreAuthorize(AuthorizationExpressions.ROLE_ADMIN_OR_OWNER)
    public ResponseObject<String> approveRefund(@PathVariable String reservationId) {
        paymentService.approveRefund(reservationId);
        return ResponseObject.success("REFUNDED");
    }

    @GetMapping("/refunds/pending")
    @PreAuthorize(AuthorizationExpressions.ROLE_ADMIN_OR_OWNER)
    public ResponseObject<List<PaymentRefundDTO>> pendingRefunds() {
        return ResponseObject.success(paymentService.listRefundRequests());
    }

    @PostMapping("/refunds/{reservationId}/reject")
    @PreAuthorize(AuthorizationExpressions.ROLE_ADMIN_OR_OWNER)
    public ResponseObject<String> rejectRefund(@PathVariable String reservationId) {
        paymentService.rejectRefund(reservationId);
        return ResponseObject.success("REJECTED");
    }

    @GetMapping("/failed")
    @PreAuthorize(AuthorizationExpressions.ROLE_ADMIN_OR_OWNER)
    public ResponseObject<List<PaymentRefundDTO>> failedPayments() {
        return ResponseObject.success(paymentService.listFailedPayments());
    }
}
