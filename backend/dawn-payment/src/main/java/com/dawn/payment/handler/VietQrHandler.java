package com.dawn.payment.handler;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.PaymentMethod;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.payment.config.payment.VietQrConfig;
import com.dawn.payment.dto.response.CallbackResult;
import com.dawn.payment.utils.VietQrUtils;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

/**
 * EMVCo VietQR payment handler supporting generic HMAC-SHA256 webhooks
 * with a 5-minute timestamp window and single-use Redis nonce anti-replay guard.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class VietQrHandler implements PaymentHandler {

    private static final long MAX_TIMESTAMP_SKEW_SECONDS = 300L;
    private static final Duration NONCE_TTL = Duration.ofMinutes(10);
    private static final String NONCE_PREFIX = "vietqr:nonce:";

    private final VietQrConfig config;
    private final StringRedisTemplate stringRedisTemplate;
    private final Clock clock;

    @Value("${service.url.frontend:http://localhost:4200}")
    private String frontendUrl;

    @Value("${dawn.app.payment.mock-enabled:false}")
    private boolean mockEnabled;

    @Override
    public boolean supports(String provider) {
        return provider != null && "VIETQR".equalsIgnoreCase(provider.trim());
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.VIETQR;
    }

    @Override
    public String createPaymentUrl(CheckoutRequest request) {
        String base = (config.getCheckoutBaseUrl() != null && !config.getCheckoutBaseUrl().isBlank())
                ? config.getCheckoutBaseUrl()
                : frontendUrl;
        String qrPayload = buildQrPayload(request.amount(), request.txnRef());
        return UriComponentsBuilder.fromUriString(base)
                .path("/payment/vietqr")
                .queryParam("txnRef", request.txnRef())
                .queryParam("reservationId", request.reservationCode())
                .queryParam("amount", request.amount())
                .queryParam("qrPayload", qrPayload)
                .build()
                .encode()
                .toUriString();
    }

    public String buildQrPayload(long amountVnd, String txnRef) {
        String accountNo = config.getAccountNo();
        if (accountNo == null || accountNo.isBlank()) {
            if (!mockEnabled) {
                throw new InvalidRequestException(ErrorCode.VIETQR_NOT_CONFIGURED);
            }
            accountNo = "0123456789";
        }
        return VietQrUtils.buildEmvCoPayload(config.getBankBin(), accountNo, amountVnd, txnRef);
    }

    public String renderQrBase64Png(String emvPayload) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(emvPayload, BarcodeFormat.QR_CODE, 320, 320);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Failed to render VietQR image", e);
        }
    }

    @Override
    public boolean verifySignature(Map<String, String> params) {
        if (mockEnabled && "MOCK_LOCAL".equals(params.get("mockMode"))) {
            return true;
        }
        String secret = config.getWebhookSecret();
        String signature = params.get("signature");
        String timestampRaw = params.get("timestamp");
        String nonce = params.get("nonce");
        String txnRef = getTxnRef(params);
        String amount = params.getOrDefault("amount", "");
        String status = params.getOrDefault("status", "");

        if (secret == null || secret.isBlank() || signature == null || timestampRaw == null || nonce == null) {
            return false;
        }
        long timestamp;
        try {
            timestamp = Long.parseLong(timestampRaw.trim());
        } catch (NumberFormatException e) {
            return false;
        }
        long nowSec = clock.instant().getEpochSecond();
        if (Math.abs(nowSec - timestamp) > MAX_TIMESTAMP_SKEW_SECONDS) {
            log.warn("Rejected VietQR webhook outside 5m timestamp window: ts={}, now={}", timestamp, nowSec);
            return false;
        }
        String canonical = timestamp + "." + nonce + "." + txnRef + "." + amount + "." + status;
        if (!VietQrUtils.verifySignatureConstantTime(secret, canonical, signature)) {
            return false;
        }
        return consumeNonce(nonce);
    }

    private boolean consumeNonce(String nonce) {
        try {
            Boolean acquired = stringRedisTemplate.opsForValue()
                    .setIfAbsent(NONCE_PREFIX + nonce.trim(), "1", NONCE_TTL);
            if (!Boolean.TRUE.equals(acquired)) {
                log.warn("Rejected replayed VietQR webhook nonce");
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            log.error("Failed to verify VietQR webhook nonce in Redis (fail-closed)", e);
            return false;
        }
    }

    @Override
    public String getTxnRef(Map<String, String> params) {
        return params.getOrDefault("txnRef", params.getOrDefault("orderCode", ""));
    }

    @Override
    public String getGatewayTransactionNo(Map<String, String> params) {
        return params.getOrDefault("gatewayTxnNo", params.getOrDefault("referenceCode", getTxnRef(params)));
    }

    @Override
    public BigDecimal getAmount(Map<String, String> params) {
        String raw = params.get("amount");
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public GatewayStatus getStatus(Map<String, String> params) {
        String status = params.getOrDefault("status", "");
        if ("SUCCESS".equalsIgnoreCase(status) || "PAID".equalsIgnoreCase(status)) {
            return GatewayStatus.SUCCESS;
        }
        if ("FAILED".equalsIgnoreCase(status) || "CANCELED".equalsIgnoreCase(status)) {
            return GatewayStatus.FAILED;
        }
        return GatewayStatus.PENDING;
    }

    @Override
    public ResponseEntity<?> ipnResponse(CallbackResult result) {
        return ResponseEntity.ok(Map.of(
                "success", result.outcome().isSuccess(),
                "outcome", result.outcome().name()
        ));
    }
}
