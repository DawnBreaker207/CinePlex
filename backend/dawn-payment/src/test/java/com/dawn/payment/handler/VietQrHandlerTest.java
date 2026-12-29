package com.dawn.payment.handler;

import com.dawn.payment.config.payment.VietQrConfig;
import com.dawn.payment.utils.VietQrUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("VietQrHandler & VietQrUtils")
class VietQrHandlerTest {

    @Test
    void emvCoPayloadContainsValidCrcAndCurrency() {
        String payload = VietQrUtils.buildEmvCoPayload("970422", "0123456789", 150000, "CP123");
        assertThat(payload).startsWith("000201010212").contains("5303704").contains("5406150000").contains("5802VN");
        String body = payload.substring(0, payload.length() - 4);
        String crc = payload.substring(payload.length() - 4);
        assertThat(crc).isEqualTo(VietQrUtils.crc16CcittFalse(body));
    }

    @Test
    @SuppressWarnings("unchecked")
    void webhookRejectsReplayAndExpiredTimestamp() {
        VietQrConfig cfg = new VietQrConfig();
        cfg.setBankBin("970422");
        cfg.setAccountNo("0123456789");
        cfg.setWebhookSecret("top-secret-webhook-key");

        Instant now = Instant.ofEpochSecond(1_700_000_000L);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent("vietqr:nonce:n-1", "1", Duration.ofMinutes(10)))
                .thenReturn(true)
                .thenReturn(false);

        VietQrHandler handler = new VietQrHandler(cfg, redis, Clock.fixed(now, ZoneOffset.UTC));

        String ts = String.valueOf(now.getEpochSecond());
        String canonical = ts + ".n-1.CP-1.100000.SUCCESS";
        String sig = VietQrUtils.hmacSha256Hex(cfg.getWebhookSecret(), canonical);

        Map<String, String> params = Map.of(
                "txnRef", "CP-1",
                "amount", "100000",
                "status", "SUCCESS",
                "timestamp", ts,
                "nonce", "n-1",
                "signature", sig
        );

        assertThat(handler.verifySignature(params)).isTrue();
        // Replayed nonce must fail
        assertThat(handler.verifySignature(params)).isFalse();

        // Expired timestamp (>5m) must fail
        String oldTs = String.valueOf(now.getEpochSecond() - 400);
        String oldSig = VietQrUtils.hmacSha256Hex(cfg.getWebhookSecret(), oldTs + ".n-2.CP-1.100000.SUCCESS");
        assertThat(handler.verifySignature(Map.of(
                "txnRef", "CP-1", "amount", "100000", "status", "SUCCESS",
                "timestamp", oldTs, "nonce", "n-2", "signature", oldSig
        ))).isFalse();
    }
}
