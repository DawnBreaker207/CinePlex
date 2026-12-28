package com.dawn.payment.handler;

/**
 * One payment attempt as sent to a gateway.
 *
 * @param txnRef          our unique reference for this attempt (VNPay vnp_TxnRef, Momo orderId);
 *                        the gateway echoes it back so the callback finds the exact attempt
 * @param reservationCode the booking being paid, for the human-readable order description
 * @param amount          whole VND, already priced server-side
 */
public record CheckoutRequest(String txnRef, String reservationCode, long amount, String clientIp) {
}
