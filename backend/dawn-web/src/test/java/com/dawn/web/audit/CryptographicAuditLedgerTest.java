package com.dawn.web.audit;

import com.dawn.common.core.model.AuditLog;
import com.dawn.common.core.service.AuditHashChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cryptographic audit ledger integrity & tamper-detection suite (ported from Auction CryptographicAuditLedgerTest).
 */
class CryptographicAuditLedgerTest {

    @Test
    @DisplayName("Valid chain links genesis -> entry1 -> entry2 -> entry3 deterministically")
    void hashChain_validSequence_verifiesCompletely() {
        AuditLog e1 = sampleEntry("RESERVATION_CONFIRMED", "RES-1", 10L, Instant.ofEpochSecond(1_700_000_001L));
        AuditLog e2 = sampleEntry("PAYMENT_PAID", "PAY-1", 10L, Instant.ofEpochSecond(1_700_000_002L));
        AuditLog e3 = sampleEntry("REFUND_APPROVED", "REF-1", 1L, Instant.ofEpochSecond(1_700_000_003L));

        String prev = AuditHashChain.GENESIS_HASH;
        for (AuditLog entry : List.of(e1, e2, e3)) {
            entry.setPrevHash(prev);
            entry.setEntryHash(AuditHashChain.computeEntryHash(prev, entry));
            assertThat(AuditHashChain.matches(entry, prev)).isTrue();
            prev = entry.getEntryHash();
        }
        assertThat(prev).hasSize(64);
    }

    @Test
    @DisplayName("Mutating any audited field invalidates the chain immediately")
    void hashChain_tamperedEntry_failsVerification() {
        AuditLog e1 = sampleEntry("PAYMENT_PAID", "PAY-99", 5L, Instant.ofEpochSecond(1_700_000_100L));
        e1.setPrevHash(AuditHashChain.GENESIS_HASH);
        e1.setEntryHash(AuditHashChain.computeEntryHash(AuditHashChain.GENESIS_HASH, e1));

        e1.setMetadata("amount=1");
        assertThat(AuditHashChain.matches(e1, AuditHashChain.GENESIS_HASH)).isFalse();
    }

    @Test
    @DisplayName("Breaking prevHash linkage or removing entryHash fails verification")
    void hashChain_brokenPrevHashOrBlankHash_failsVerification() {
        AuditLog e1 = sampleEntry("USER_LOCKED", "7", 1L, Instant.ofEpochSecond(1_700_000_200L));
        e1.setPrevHash(AuditHashChain.GENESIS_HASH);
        e1.setEntryHash(AuditHashChain.computeEntryHash(AuditHashChain.GENESIS_HASH, e1));

        assertThat(AuditHashChain.matches(e1, "f".repeat(64))).isFalse();

        e1.setEntryHash(null);
        assertThat(AuditHashChain.matches(e1, AuditHashChain.GENESIS_HASH)).isFalse();
    }

    private static AuditLog sampleEntry(String action, String entityId, Long actorId, Instant createdAt) {
        return AuditLog.builder()
                .action(action)
                .entity("BOOKING")
                .entityId(entityId)
                .actorId(actorId)
                .fromState("PENDING")
                .toState("CONFIRMED")
                .status("SUCCESS")
                .ipAddress("127.0.0.1")
                .metadata("amount=150000")
                .createdAt(createdAt)
                .build();
    }
}
