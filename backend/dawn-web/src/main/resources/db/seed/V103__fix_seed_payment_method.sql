-- V103__fix_seed_payment_method.sql: Align seeded payment.method with PaymentMethod enum (no CARD_POS).
UPDATE payment
SET method = 'VIETQR'
WHERE method = 'CARD_POS';
