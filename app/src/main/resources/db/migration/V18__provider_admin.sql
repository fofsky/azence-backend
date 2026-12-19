ALTER TABLE provider.profiles
    ADD COLUMN suspended boolean NOT NULL DEFAULT false,
    ADD COLUMN suspension_reason varchar(500);

CREATE TABLE payments.subscription_grants (
    id uuid PRIMARY KEY,
    provider_id uuid NOT NULL,
    plan varchar(16) NOT NULL,
    amount_cents bigint NOT NULL,
    started_on date NOT NULL,
    ended_on date NOT NULL,
    refunded boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    CONSTRAINT subscription_grants_dates CHECK (ended_on >= started_on)
);

CREATE INDEX idx_subscription_grants_provider_id ON payments.subscription_grants (provider_id);
