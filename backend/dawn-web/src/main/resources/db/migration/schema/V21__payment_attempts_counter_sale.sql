-- 1. Payment attempts get their own reference.
--    Before: vnp_TxnRef / Momo orderId was the reservation code, so a retry after a failed
--    attempt reused the same gateway reference and callbacks could not tell attempts apart.
--    txn_ref is what we send to the gateway; gateway_txn_ref keeps the gateway's own
--    transaction number (vnp_TransactionNo / Momo transId) once it is known.
ALTER TABLE payment ADD COLUMN txn_ref VARCHAR(64) NULL AFTER payment_intent_id;
UPDATE payment SET txn_ref = CONCAT('LEGACY', id) WHERE txn_ref IS NULL;
ALTER TABLE payment MODIFY COLUMN txn_ref VARCHAR(64) NOT NULL;
ALTER TABLE payment ADD UNIQUE KEY uk_payment_txn_ref (txn_ref);

-- gateway_txn_ref is unknown until the gateway answers.
ALTER TABLE payment MODIFY COLUMN gateway_txn_ref VARCHAR(255) NULL;

-- The mock gateway (local dev only) needs its own method instead of hiding behind UNKNOWN.
ALTER TABLE payment MODIFY COLUMN method ENUM('MOMO','VNPAY','ZALOPAY','MOCK','UNKNOWN') NOT NULL;

-- 2. At most one captured payment per reservation.
--    MySQL has no partial unique index, so a generated column carries the reservation code
--    only while the row is PAID (NULLs never collide in a UNIQUE index).
ALTER TABLE payment
    ADD COLUMN paid_reservation_code VARCHAR(20)
        GENERATED ALWAYS AS (IF(status = 'PAID', reservation_code, NULL)) STORED,
    ADD UNIQUE KEY uk_payment_one_paid_per_reservation (paid_reservation_code);

-- 3. Counter (box office) sales.
--    Before: user_id was the staff member and the walk-in customer's name/phone were only
--    echoed in the HTTP response, then lost.
ALTER TABLE reservation
    ADD COLUMN channel        ENUM('ONLINE','COUNTER') NOT NULL DEFAULT 'ONLINE' AFTER showtime_id,
    ADD COLUMN customer_name  VARCHAR(100) NULL AFTER channel,
    ADD COLUMN customer_phone VARCHAR(20)  NULL AFTER customer_name;
