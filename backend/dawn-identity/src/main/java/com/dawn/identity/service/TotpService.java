package com.dawn.identity.service;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.URole;
import com.dawn.common.core.crypto.SecretEnvelope;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.service.AuditHashChain;
import com.dawn.identity.model.User;
import com.dawn.identity.model.UserTotpBackupCode;
import com.dawn.identity.model.UserTotpSecret;
import com.dawn.identity.repository.UserTotpBackupCodeRepository;
import com.dawn.identity.repository.UserTotpSecretRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java RFC 6238 TOTP MFA service (6-digit, 30s period, ±1 step clock skew)
 * with AES-256-GCM encrypted secrets and SHA-256 hashed single-use backup codes.
 */
@Service
@RequiredArgsConstructor
public class TotpService {

    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int SECRET_BYTES = 20;
    private static final int BACKUP_CODE_COUNT = 8;
    private static final int PERIOD_SECONDS = 30;
    private static final int DIGITS = 6;
    private static final String ISSUER = "CinePlex";

    private final UserTotpSecretRepository totpSecretRepository;
    private final UserTotpBackupCodeRepository backupCodeRepository;
    private final SecretEnvelope secretEnvelope;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.mfa.enforce-admins:false}")
    private boolean enforceAdmins;

    public boolean isEnforceAdmins() {
        return enforceAdmins;
    }

    public boolean isEnabled(Long userId) {
        return totpSecretRepository.findByUserId(userId)
                .map(UserTotpSecret::isEnabled)
                .orElse(false);
    }

    public boolean isPrivileged(User user) {
        return user.getRoles() != null && user.getRoles().stream()
                .anyMatch(r -> r.getName() == URole.ADMIN || r.getName() == URole.OWNER);
    }

    public boolean requiresSetup(User user) {
        return enforceAdmins && isPrivileged(user) && !isEnabled(user.getId());
    }

    @Transactional
    public SetupPayload beginSetup(Long userId, String accountLabel) {
        Instant now = clock.instant();
        String base32Secret = generateBase32Secret();
        UserTotpSecret entity = totpSecretRepository.findByUserId(userId)
                .orElseGet(() -> UserTotpSecret.builder()
                        .userId(userId)
                        .createdAt(now)
                        .build());
        if (entity.isEnabled()) {
            throw new InvalidRequestException(ErrorCode.MFA_ALREADY_ENABLED);
        }
        entity.setSecretEncrypted(secretEnvelope.encrypt(base32Secret));
        entity.setEnabled(false);
        entity.setUpdatedAt(now);
        totpSecretRepository.save(entity);

        String otpAuthUri = buildOtpAuthUri(accountLabel, base32Secret);
        return new SetupPayload(base32Secret, otpAuthUri);
    }

    @Transactional
    public List<String> enable(Long userId, String code) {
        UserTotpSecret entity = totpSecretRepository.findByUserId(userId)
                .orElseThrow(() -> new InvalidRequestException(ErrorCode.MFA_SETUP_REQUIRED));
        if (entity.isEnabled()) {
            throw new InvalidRequestException(ErrorCode.MFA_ALREADY_ENABLED);
        }
        String secret = secretEnvelope.decrypt(entity.getSecretEncrypted());
        if (!verifyCode(secret, code, clock.instant())) {
            throw new InvalidRequestException(ErrorCode.MFA_INVALID_CODE);
        }
        Instant now = clock.instant();
        entity.setEnabled(true);
        entity.setEnabledAt(now);
        entity.setUpdatedAt(now);
        totpSecretRepository.save(entity);
        return regenerateBackupCodesInternal(userId, now);
    }

    @Transactional
    public void disable(Long userId, String code) {
        UserTotpSecret entity = totpSecretRepository.findByUserId(userId)
                .orElseThrow(() -> new InvalidRequestException(ErrorCode.MFA_NOT_ENABLED));
        if (!entity.isEnabled()) {
            throw new InvalidRequestException(ErrorCode.MFA_NOT_ENABLED);
        }
        if (!verifyUserCodeOrBackup(userId, code)) {
            throw new InvalidRequestException(ErrorCode.MFA_INVALID_CODE);
        }
        entity.setEnabled(false);
        entity.setUpdatedAt(clock.instant());
        totpSecretRepository.save(entity);
        backupCodeRepository.deleteByUserId(userId);
    }

    @Transactional
    public List<String> regenerateBackupCodes(Long userId, String code) {
        if (!isEnabled(userId)) {
            throw new InvalidRequestException(ErrorCode.MFA_NOT_ENABLED);
        }
        if (!verifyUserCodeOrBackup(userId, code)) {
            throw new InvalidRequestException(ErrorCode.MFA_INVALID_CODE);
        }
        return regenerateBackupCodesInternal(userId, clock.instant());
    }

    @Transactional
    public boolean verifyUserCodeOrBackup(Long userId, String code) {
        if (code == null || code.isBlank()) {
            return false;
        }
        String normalized = code.trim().replace(" ", "").replace("-", "").toUpperCase(Locale.ROOT);
        UserTotpSecret entity = totpSecretRepository.findByUserId(userId).orElse(null);
        if (entity == null || !entity.isEnabled()) {
            return false;
        }
        String secret = secretEnvelope.decrypt(entity.getSecretEncrypted());
        if (normalized.length() == DIGITS && verifyCode(secret, normalized, clock.instant())) {
            return true;
        }
        String candidateHash = AuditHashChain.sha256Hex(normalized);
        List<UserTotpBackupCode> activeCodes = backupCodeRepository.findByUserIdAndUsedFalse(userId);
        for (UserTotpBackupCode backup : activeCodes) {
            if (backup.getCodeHash().equals(candidateHash)) {
                backup.setUsed(true);
                backup.setUsedAt(clock.instant());
                backupCodeRepository.save(backup);
                return true;
            }
        }
        return false;
    }

    public boolean verifyCode(String base32Secret, String code, Instant now) {
        if (base32Secret == null || code == null) {
            return false;
        }
        String trimmed = code.trim();
        if (trimmed.length() != DIGITS || !trimmed.chars().allMatch(Character::isDigit)) {
            return false;
        }
        byte[] keyBytes = decodeBase32(base32Secret);
        long currentStep = now.getEpochSecond() / PERIOD_SECONDS;
        for (long delta = -1; delta <= 1; delta++) {
            if (generateTotp(keyBytes, currentStep + delta).equals(trimmed)) {
                return true;
            }
        }
        return false;
    }

    public String generateTotp(byte[] keyBytes, long step) {
        try {
            byte[] counter = ByteBuffer.allocate(8).putLong(step).array();
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(keyBytes, "HmacSHA1"));
            byte[] hash = mac.doFinal(counter);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % 1_000_000;
            return String.format(Locale.ROOT, "%06d", otp);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 unavailable", e);
        }
    }

    private List<String> regenerateBackupCodesInternal(Long userId, Instant now) {
        backupCodeRepository.deleteByUserId(userId);
        List<String> plaintext = new ArrayList<>(BACKUP_CODE_COUNT);
        for (int i = 0; i < BACKUP_CODE_COUNT; i++) {
            String raw = generateBackupCode();
            plaintext.add(raw);
            backupCodeRepository.save(UserTotpBackupCode.builder()
                    .userId(userId)
                    .codeHash(AuditHashChain.sha256Hex(raw))
                    .used(false)
                    .createdAt(now)
                    .build());
        }
        return plaintext;
    }

    private String generateBase32Secret() {
        byte[] buffer = new byte[SECRET_BYTES];
        secureRandom.nextBytes(buffer);
        return encodeBase32(buffer);
    }

    private String generateBackupCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            sb.append(chars.charAt(secureRandom.nextInt(chars.length())));
        }
        return sb.toString();
    }

    private String buildOtpAuthUri(String accountLabel, String secret) {
        String encodedIssuer = URLEncoder.encode(ISSUER, StandardCharsets.UTF_8);
        String encodedAccount = URLEncoder.encode(accountLabel == null ? "user" : accountLabel, StandardCharsets.UTF_8);
        return "otpauth://totp/" + encodedIssuer + ":" + encodedAccount
                + "?secret=" + secret
                + "&issuer=" + encodedIssuer
                + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + PERIOD_SECONDS;
    }

    static String encodeBase32(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                sb.append(BASE32_ALPHABET.charAt((buffer >> (bitsLeft - 5)) & 0x1F));
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            sb.append(BASE32_ALPHABET.charAt((buffer << (5 - bitsLeft)) & 0x1F));
        }
        return sb.toString();
    }

    static byte[] decodeBase32(String secret) {
        String cleaned = secret.trim().toUpperCase(Locale.ROOT).replace("=", "").replace(" ", "");
        int buffer = 0;
        int bitsLeft = 0;
        byte[] result = new byte[cleaned.length() * 5 / 8];
        int index = 0;
        for (int i = 0; i < cleaned.length(); i++) {
            int val = BASE32_ALPHABET.indexOf(cleaned.charAt(i));
            if (val < 0) {
                throw new IllegalArgumentException("Invalid Base32 character in TOTP secret");
            }
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                result[index++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return result;
    }

    public record SetupPayload(String secret, String otpAuthUri) {
    }
}
