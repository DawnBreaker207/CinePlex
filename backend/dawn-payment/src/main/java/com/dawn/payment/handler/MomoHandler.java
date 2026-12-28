package com.dawn.payment.handler;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.PaymentMethod;
import com.dawn.payment.config.payment.MomoConfig;
import com.dawn.payment.dto.response.CallbackResult;
import com.dawn.payment.utils.MomoUtils;
import com.dawn.common.core.exception.wrapper.InternalServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class MomoHandler implements PaymentHandler {

    private final MomoConfig momoConfig;

    private final RestClient restClient;

    @Override
    public boolean supports(String provider) {
        return "momo".equalsIgnoreCase(provider);
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.MOMO;
    }

    @Override
    public String createPaymentUrl(CheckoutRequest request) {
        Map<String, String> momoParamsMap = momoConfig.getMomoConfig();

        momoParamsMap.put("orderId", request.reservationCode());
        momoParamsMap.put("orderInfo", "Thanh toan don hang: " + request.reservationCode());
        momoParamsMap.put("requestId", UUID.randomUUID().toString());
        momoParamsMap.put("amount", String.valueOf(request.amount()));
        momoParamsMap.put("extraData", "Khong co khuyen mai");
        momoParamsMap.put("signature", MomoUtils.sign(momoParamsMap, momoConfig));

        String momoApiUrl = momoConfig.getMomo_PayUrl() + "/create";
        Map<String, Object> response = restClient.post()
                .uri(momoApiUrl)
                .body(momoParamsMap)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        if (response == null || response.get("payUrl") == null) {
            throw new InternalServiceException(ErrorCode.MOMO_PAYMENT_FAILED.format());
        }
        return (String) response.get("payUrl");
    }

    @Override
    public boolean verifySignature(Map<String, String> params) {
        String signature = params.get("signature");
        String calculateSign = MomoUtils.sign(params, momoConfig);
        return calculateSign.equalsIgnoreCase(signature);
    }

    @Override
    public String getTxnRef(Map<String, String> params) {
        return params.get("orderId");
    }

    @Override
    public String getGatewayTransactionNo(Map<String, String> params) {
        return params.get("transId");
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
            log.warn("Invalid Momo amount '{}'", amount);
            return null;
        }
    }

    @Override
    public GatewayStatus getStatus(Map<String, String> params) {
        String resultCode = params.get("resultCode");
        if ("0".equals(resultCode)) {
            return GatewayStatus.SUCCESS;
        }
        // Momo: resultCode 1000+ = pending, others = failed
        if (resultCode != null && resultCode.startsWith("10")) {
            return GatewayStatus.PENDING;
        }
        return GatewayStatus.FAILED;
    }

    @Override
    public ResponseEntity<?> ipnResponse(CallbackResult result) {
        // Momo IPN expects HTTP 204 No Content on success
        return ResponseEntity.noContent().build();
    }
}
