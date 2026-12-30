package com.dawn.payment.handler;

import com.dawn.common.core.constant.PaymentMethod;
import com.dawn.payment.dto.response.CallbackResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Local-development gateway: the "checkout page" is just a redirect straight back to our callback.
 * <p>
 * It has NO signature, so anyone who can reach the callback can mark an attempt as paid.
 * It only exists when {@code dawn.app.payment.mock-enabled=true} (off by default) and must never
 * be enabled on a public deployment.
 * <p>
 * To exercise failure paths by hand, edit the redirect URL before following it:
 * {@code status=FAILED} (declined), {@code status=PENDING}, or a different {@code amount}
 * (amount mismatch → refund queue).
 */
@Component
@ConditionalOnProperty(name = "dawn.app.payment.mock-enabled", havingValue = "true")
@Slf4j
public class MockPaymentHandler implements PaymentHandler {

    @Value("${service.url.base}")
    private String backendBaseUrl;

    @Override
    public boolean supports(String provider) {
        return "mock".equalsIgnoreCase(provider);
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.MOCK;
    }

    @Override
    public String createPaymentUrl(CheckoutRequest request) {
        return UriComponentsBuilder.fromUriString(backendBaseUrl)
                .path("/api/v1/payment/callback/mock")
                .queryParam("txnRef", request.txnRef())
                .queryParam("amount", request.amount())
                .queryParam("status", "SUCCESS")
                .build()
                .toUriString();
    }

    @Override
    public boolean verifySignature(Map<String, String> params) {
        return params.get("txnRef") != null;
    }

    @Override
    public String getTxnRef(Map<String, String> params) {
        return params.get("txnRef");
    }

    @Override
    public String getGatewayTransactionNo(Map<String, String> params) {
        return "MOCK-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    @Override
    public BigDecimal getAmount(Map<String, String> params) {
        String amount = params.get("amount");
        if (amount == null || amount.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(amount);
        } catch (NumberFormatException e) {
            log.warn("Invalid mock amount '{}'", amount);
            return null;
        }
    }

    @Override
    public GatewayStatus getStatus(Map<String, String> params) {
        String status = params.getOrDefault("status", "");
        return switch (status.toUpperCase()) {
            case "SUCCESS" -> GatewayStatus.SUCCESS;
            case "PENDING" -> GatewayStatus.PENDING;
            default -> GatewayStatus.FAILED;
        };
    }

    @Override
    public ResponseEntity<?> ipnResponse(CallbackResult result) {
        return ResponseEntity.ok(Map.of("outcome", result.outcome().name()));
    }
}
