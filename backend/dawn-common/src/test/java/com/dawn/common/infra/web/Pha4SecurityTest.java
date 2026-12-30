package com.dawn.common.infra.web;

import com.dawn.common.core.crypto.SecretEnvelope;
import com.dawn.common.core.model.AuditLog;
import com.dawn.common.core.service.AuditHashChain;
import com.dawn.common.infra.security.TokenRevocationService;
import com.dawn.common.infra.storage.ImageOptimizer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Pha 4 Common Security & Storage Hardening")
class Pha4SecurityTest {

    @Test
    void clientIps_ignoresSpoofedHeaderFromUntrustedRemote() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("203.0.113.50");
        req.addHeader("X-Forwarded-For", "1.2.3.4");
        assertThat(ClientIps.resolve(req)).isEqualTo("203.0.113.50");
    }

    @Test
    void clientIps_trustsHeaderFromLocalReverseProxy() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        req.addHeader("X-Forwarded-For", "198.51.100.22, 10.0.0.1");
        assertThat(ClientIps.resolve(req)).isEqualTo("198.51.100.22");
    }

    @Test
    void ssrfValidator_blocksPrivateLoopbackAndMetadataUrls() {
        assertThat(SsrfValidator.isSafeExternalUrl("http://127.0.0.1:8888/actuator")).isFalse();
        assertThat(SsrfValidator.isSafeExternalUrl("http://169.254.169.254/latest/meta-data/")).isFalse();
        assertThat(SsrfValidator.isSafeExternalUrl("http://10.0.0.5/internal")).isFalse();
        assertThat(SsrfValidator.isSafeExternalUrl("file:///etc/passwd")).isFalse();
        assertThat(SsrfValidator.isSafeExternalUrl("http://localhost/admin")).isFalse();
    }

    @Test
    void secretEnvelope_roundTripsAndDetectsTampering() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        SecretEnvelope env = new SecretEnvelope(key);
        String enc = env.encrypt("super-secret-rsa-private-key");
        assertThat(enc).startsWith("v1:");
        assertThat(env.decrypt(enc)).isEqualTo("super-secret-rsa-private-key");
        assertThatThrownBy(() -> env.decrypt(enc.substring(0, enc.length() - 2) + "AA"))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void auditHashChain_detectsTamperedEntry() {
        Instant ts = Instant.ofEpochSecond(1_700_000_000L);
        AuditLog first = AuditLog.builder()
                .action("PAYMENT_PAID")
                .entity("PAYMENT")
                .entityId("RES-1")
                .status("SUCCESS")
                .createdAt(ts)
                .prevHash(AuditHashChain.GENESIS_HASH)
                .build();
        first.setEntryHash(AuditHashChain.computeEntryHash(AuditHashChain.GENESIS_HASH, first));

        assertThat(AuditHashChain.matches(first, AuditHashChain.GENESIS_HASH)).isTrue();
        first.setEntityId("RES-TAMPERED");
        assertThat(AuditHashChain.matches(first, AuditHashChain.GENESIS_HASH)).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void tokenRevocation_rejectsOlderIssuedAtAndAllowsFreshToken() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        Instant revokedAt = Instant.ofEpochSecond(1_700_000_100L);
        when(ops.get("auth:revoked:sub:42")).thenReturn(String.valueOf(revokedAt.toEpochMilli()));

        TokenRevocationService svc = new TokenRevocationService(
                redis, Clock.fixed(revokedAt, ZoneOffset.UTC), 900_000L);

        assertThat(svc.isRevoked(42L, "alice", Instant.ofEpochSecond(1_700_000_050L))).isTrue();
        assertThat(svc.isRevoked(42L, "alice", Instant.ofEpochSecond(1_700_000_105L))).isFalse();
    }

    @Test
    void imageOptimizer_resizesOversizedImageToCompactJpeg() throws Exception {
        BufferedImage big = new BufferedImage(2400, 1200, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(big, "png", baos);

        ImageOptimizer optimizer = new ImageOptimizer();
        ImageOptimizer.OptimizedImage out = optimizer.optimize(baos.toByteArray(), 800);
        assertThat(out.bytes()).isNotEmpty();
        assertThat(out.extension()).isIn("jpg", "webp");
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(out.bytes()));
        assertThat(decoded.getWidth()).isLessThanOrEqualTo(800);
        assertThat(decoded.getHeight()).isLessThanOrEqualTo(800);
    }
}
