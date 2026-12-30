package com.dawn.common.core.service;

import com.dawn.common.core.model.AuditLog;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Pure SHA-256 cryptographic hash-chain calculator for tamper-evident audit logs.
 * Uses epoch seconds to match MySQL DATETIME precision across round-trips.
 */
public final class AuditHashChain {

    public static final String GENESIS_HASH = "0".repeat(64);
    private static final char SEP = '|';

    private AuditHashChain() {
    }

    public static String computeEntryHash(String prevHash, AuditLog entry) {
        String effectivePrev = (prevHash == null || prevHash.isBlank()) ? GENESIS_HASH : prevHash;
        String payload = effectivePrev
                + SEP + nullToEmpty(entry.getAction())
                + SEP + nullToEmpty(entry.getEntity())
                + SEP + nullToEmpty(entry.getEntityId())
                + SEP + (entry.getActorId() == null ? "" : entry.getActorId())
                + SEP + nullToEmpty(entry.getFromState())
                + SEP + nullToEmpty(entry.getToState())
                + SEP + nullToEmpty(entry.getStatus())
                + SEP + nullToEmpty(entry.getIpAddress())
                + SEP + nullToEmpty(entry.getMetadata())
                + SEP + nullToEmpty(entry.getOldValue())
                + SEP + nullToEmpty(entry.getNewValue())
                + SEP + (entry.getCreatedAt() == null ? "" : entry.getCreatedAt().getEpochSecond());
        return sha256Hex(payload);
    }

    public static boolean matches(AuditLog entry, String expectedPrevHash) {
        if (entry == null || entry.getEntryHash() == null || entry.getEntryHash().isBlank()) {
            return false;
        }
        String prev = entry.getPrevHash();
        if (!Objects.equals(expectedPrevHash, prev)) {
            return false;
        }
        return Objects.equals(entry.getEntryHash(), computeEntryHash(expectedPrevHash, entry));
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
