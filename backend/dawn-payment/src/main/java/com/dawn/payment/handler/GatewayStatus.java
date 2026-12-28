package com.dawn.payment.handler;

/** What a (signature-verified) gateway callback says about the money. */
public enum GatewayStatus {
    /** Money captured. */
    SUCCESS,
    /** Declined, canceled by the customer, timed out: no money moved. */
    FAILED,
    /** Not final yet; wait for the next notification. */
    PENDING
}
