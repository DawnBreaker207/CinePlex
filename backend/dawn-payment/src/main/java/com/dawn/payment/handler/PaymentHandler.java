package com.dawn.payment.handler;

import com.dawn.common.core.constant.PaymentMethod;
import com.dawn.payment.dto.response.CallbackResult;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Adapter for one payment gateway. Everything gateway-specific lives behind this interface;
 * {@code PaymentServiceImpl} owns the state machine and never looks at raw gateway fields.
 */
public interface PaymentHandler {

    boolean supports(String provider);

    PaymentMethod method();

    /** Builds the URL the customer is redirected to for this attempt. */
    String createPaymentUrl(CheckoutRequest request);

    /** Signature check only. Whether the payment succeeded is {@link #getStatus}. */
    boolean verifySignature(Map<String, String> params);

    /** Our attempt reference, as echoed back by the gateway. */
    String getTxnRef(Map<String, String> params);

    /** The gateway's own transaction number, kept for reconciliation and refunds. */
    String getGatewayTransactionNo(Map<String, String> params);

    /** Captured amount in VND, or null when the callback does not carry one. */
    BigDecimal getAmount(Map<String, String> params);

    GatewayStatus getStatus(Map<String, String> params);

    /** The HTTP answer this gateway expects from a server-to-server notification. */
    ResponseEntity<?> ipnResponse(CallbackResult result);
}
