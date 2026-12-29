package com.dawn.payment.utils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/**
 * EMVCo VietQR TLV payload builder (CRC-16/CCITT-FALSE) and generic HMAC-SHA256 webhook verifier
 * compatible with SePay / Casso / PayOS webhooks.
 */
public final class VietQrUtils {

    private static final String NAPAS_AID = "A000000727";
    private static final String QR_TRANSFER_SERVICE = "QRIBFTTA";

    private VietQrUtils() {
    }

    public static String buildEmvCoPayload(String bankBin, String accountNo, long amountVnd, String purpose) {
        String safeBin = bankBin == null ? "" : bankBin.trim();
        String safeAccount = accountNo == null ? "" : accountNo.trim();
        String safePurpose = sanitizePurpose(purpose);

        String beneficiary = tlv("00", safeBin) + tlv("01", safeAccount);
        String merchantAccountInfo = tlv("00", NAPAS_AID)
                + tlv("01", beneficiary)
                + tlv("02", QR_TRANSFER_SERVICE);

        StringBuilder payload = new StringBuilder();
        payload.append(tlv("00", "01"));             // Payload Format Indicator
        payload.append(tlv("01", amountVnd > 0 ? "12" : "11")); // Dynamic vs Static QR
        payload.append(tlv("38", merchantAccountInfo));
        payload.append(tlv("53", "704"));            // VND ISO 4217
        if (amountVnd > 0) {
            payload.append(tlv("54", String.valueOf(amountVnd)));
        }
        payload.append(tlv("58", "VN"));
        if (!safePurpose.isEmpty()) {
            payload.append(tlv("62", tlv("08", safePurpose)));
        }
        payload.append("6304");
        payload.append(crc16CcittFalse(payload.toString()));
        return payload.toString();
    }

    public static String hmacSha256Hex(String secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    public static boolean verifySignatureConstantTime(String secret, String canonicalPayload, String providedHex) {
        if (secret == null || secret.isBlank() || providedHex == null || providedHex.isBlank()) {
            return false;
        }
        String expected = hmacSha256Hex(secret, canonicalPayload);
        return MessageDigest.isEqual(
                expected.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8),
                providedHex.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }

    public static String crc16CcittFalse(String input) {
        int crc = 0xFFFF;
        byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        for (byte b : bytes) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                if ((crc & 0x8000) != 0) {
                    crc = ((crc << 1) ^ 0x1021) & 0xFFFF;
                } else {
                    crc = (crc << 1) & 0xFFFF;
                }
            }
        }
        return String.format(Locale.ROOT, "%04X", crc & 0xFFFF);
    }

    private static String tlv(String id, String value) {
        String v = value == null ? "" : value;
        return String.format(Locale.ROOT, "%s%02d%s", id, v.length(), v);
    }

    private static String sanitizePurpose(String purpose) {
        if (purpose == null) {
            return "";
        }
        String cleaned = purpose.replaceAll("[^A-Za-z0-9 -]", "").trim();
        return cleaned.length() > 25 ? cleaned.substring(0, 25) : cleaned;
    }
}
