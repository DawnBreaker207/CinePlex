package com.dawn.common.core.dto.event;

/**
 * Synchronous domain event published inside {@code AccountPrivacyServiceImpl} transaction
 * so other modules (e.g. {@code dawn-booking}) can scrub historical customer PII while
 * preserving accounting/ledger rows.
 */
public record UserAnonymizedEvent(Long userId) {
}
