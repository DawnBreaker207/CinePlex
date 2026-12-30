package com.dawn.identity.service;

import com.dawn.common.core.crypto.SecretEnvelope;
import com.dawn.identity.repository.UserTotpBackupCodeRepository;
import com.dawn.identity.repository.UserTotpSecretRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("TotpService RFC 6238")
class TotpServiceTest {

    @Test
    void verifiesGeneratedCodeWithinSkewWindowAndRejectsWrongCode() {
        Clock clock = Clock.fixed(Instant.ofEpochSecond(1_700_000_000L), ZoneOffset.UTC);
        TotpService totp = new TotpService(
                mock(UserTotpSecretRepository.class),
                mock(UserTotpBackupCodeRepository.class),
                new SecretEnvelope("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)),
                clock);

        String secret = TotpService.encodeBase32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));
        byte[] decoded = TotpService.decodeBase32(secret);
        long step = clock.instant().getEpochSecond() / 30L;
        String code = totp.generateTotp(decoded, step);

        assertThat(code).hasSize(6);
        assertThat(totp.verifyCode(secret, code, clock.instant())).isTrue();
        assertThat(totp.verifyCode(secret, code, clock.instant().plusSeconds(25))).isTrue();
        assertThat(totp.verifyCode(secret, code, clock.instant().plusSeconds(120))).isFalse();
        assertThat(totp.verifyCode(secret, "000000", clock.instant())).isEqualTo(code.equals("000000"));
    }
}
