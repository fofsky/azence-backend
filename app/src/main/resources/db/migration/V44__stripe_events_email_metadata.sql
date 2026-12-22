-- Rollback manuel : DROP TABLE payments.card_expiry_notifications; DROP INDEX ...; ALTER stripe_events DROP COLUMN ...

ALTER TABLE payments.stripe_events
    ADD COLUMN IF NOT EXISTS livemode boolean,
    ADD COLUMN IF NOT EXISTS object_id varchar(128),
    ADD COLUMN IF NOT EXISTS email_status varchar(24);

UPDATE payments.stripe_events
SET email_status = 'pending'
WHERE email_status IS NULL;

ALTER TABLE payments.stripe_events
    ALTER COLUMN email_status SET NOT NULL,
    ALTER COLUMN email_status SET DEFAULT 'pending';

CREATE INDEX IF NOT EXISTS idx_stripe_events_email_status
    ON payments.stripe_events (email_status);

CREATE INDEX IF NOT EXISTS idx_stripe_events_type
    ON payments.stripe_events (type);

CREATE INDEX IF NOT EXISTS idx_stripe_events_object_id
    ON payments.stripe_events (object_id)
    WHERE object_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS payments.card_expiry_notifications (
    id uuid PRIMARY KEY,
    agency_id uuid NOT NULL,
    payment_method_id varchar(64) NOT NULL,
    exp_year integer NOT NULL,
    exp_month integer NOT NULL,
    notified_at timestamptz NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_card_expiry_agency_pm_period
    ON payments.card_expiry_notifications (agency_id, payment_method_id, exp_year, exp_month);