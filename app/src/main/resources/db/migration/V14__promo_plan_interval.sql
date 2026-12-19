ALTER TABLE payments.promo_codes
    ADD COLUMN plan_interval varchar(16) NOT NULL DEFAULT 'month';

ALTER TABLE payments.promo_codes
    ADD CONSTRAINT promo_codes_plan_interval_known CHECK (plan_interval IN ('month', 'year'));
