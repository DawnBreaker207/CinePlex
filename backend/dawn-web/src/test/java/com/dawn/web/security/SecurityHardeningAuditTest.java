package com.dawn.web.security;

import com.dawn.common.infra.web.ClientIps;
import com.dawn.common.infra.web.SsrfValidator;
import com.dawn.payment.utils.VietQrUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Security hardening audit suite (ported from Auction SecurityHardeningAuditTest).
 * Verifies SSRF blocking, spoofed IP rejection, and constant-time HMAC webhook checks.
 */
class SecurityHardeningAuditTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "http://127.0.0.1:8080/actuator",
            "http://localhost/admin",
            "http://169.254.169.254/latest/meta-data/",
            "http://10.0.0.1/internal",
            "http://192.168.1.10/secret",
            "http://metadata.google.internal/computeMetadata/v1/",
            "file:///etc/passwd",
            "ftp://example.com/file",
            "javascript:alert(1)"
    })
    @DisplayName("E21: SSRF validator blocks loopback, RFC1918, metadata, and non-HTTP schemes")
    void ssrfValidator_blocksUnsafeTargets(String url) {
        assertThat(SsrfValidator.isSafeExternalUrl(url)).isFalse();
        assertThatThrownBy(() -> SsrfValidator.assertSafeExternalUrl(url))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("E17: ClientIps ignores spoofed X-Forwarded-For from untrusted socket peer")
    void clientIps_ignoresSpoofedHeaderFromUntrustedPeer() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.42");
        request.addHeader("X-Forwarded-For", "1.2.3.4");
        request.addHeader("X-Real-IP", "5.6.7.8");

        assertThat(ClientIps.resolve(request)).isEqualTo("203.0.113.42");
    }

    @Test
    @DisplayName("E17: ClientIps trusts X-Forwarded-For from local reverse proxy loopback")
    void clientIps_trustsHeaderFromLoopbackProxy() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "198.51.100.25, 10.0.0.1");

        assertThat(ClientIps.resolve(request)).isEqualTo("198.51.100.25");
    }

    @Test
    @DisplayName("E17: ClientIps rejects invalid characters inside X-Forwarded-For")
    void clientIps_rejectsInjectedForwardedHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "1.2.3.4\r\nInjected: yes");

        assertThat(ClientIps.resolve(request)).isEqualTo("127.0.0.1");
    }

    @Test
    @DisplayName("E24: VietQR HMAC verification rejects tampered payload, bad secret, and empty signature")
    void vietQrHmac_rejectsTamperedSignatures() {
        String secret = "test-webhook-secret";
        String canonical = "CP-001|120000|1700000000|nonce-1";
        String validSig = VietQrUtils.hmacSha256Hex(secret, canonical);

        assertThat(VietQrUtils.verifySignatureConstantTime(secret, canonical, validSig)).isTrue();
        assertThat(VietQrUtils.verifySignatureConstantTime(secret, canonical + "x", validSig)).isFalse();
        assertThat(VietQrUtils.verifySignatureConstantTime("wrong-secret", canonical, validSig)).isFalse();
        assertThat(VietQrUtils.verifySignatureConstantTime(secret, canonical, "")).isFalse();
        assertThat(VietQrUtils.verifySignatureConstantTime(secret, canonical, "deadbeef")).isFalse();
    }

    @Test
    @DisplayName("E24: VietQR EMVCo payload contains valid CRC-16/CCITT-FALSE checksum")
    void vietQrEmvCo_producesValidCrcChecksum() {
        String payload = VietQrUtils.buildEmvCoPayload("970422", "0123456789", 150000L, "CP-E2E-1");
        assertThat(payload).startsWith("000201").contains("5303704").contains("5406150000").contains("6304");

        String withoutCrc = payload.substring(0, payload.length() - 4);
        String actualCrc = payload.substring(payload.length() - 4);
        assertThat(actualCrc).isEqualTo(VietQrUtils.crc16CcittFalse(withoutCrc));
    }
}
