ALTER TABLE payments.charges
    ADD COLUMN IF NOT EXISTS refunded_amount_cents BIGINT;