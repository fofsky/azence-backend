CREATE TABLE payments.customers (
    id uuid PRIMARY KEY,
    provider_id uuid NOT NULL UNIQUE,
    stripe_customer_id varchar(64) NOT NULL UNIQUE
);

CREATE TABLE payments.subscriptions (
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES payments.customers (id),
    plan varchar(16) NOT NULL,
    status varchar(32) NOT NULL,
    renewal_at timestamptz
);

CREATE TABLE payments.connect_accounts (
    id uuid PRIMARY KEY,
    provider_id uuid NOT NULL UNIQUE,
    stripe_account_id varchar(64) NOT NULL UNIQUE,
    status varchar(32) NOT NULL
);

CREATE TABLE payments.charges (
    id uuid PRIMARY KEY,
    request_id uuid NOT NULL UNIQUE,
    provider_id uuid,
    amount_cents bigint NOT NULL,
    currency char(3) NOT NULL,
    stripe_payment_intent_id varchar(64) UNIQUE,
    status varchar(32) NOT NULL
);

CREATE INDEX idx_charges_provider_id ON payments.charges (provider_id);

CREATE TABLE payments.stripe_events (
    event_id varchar(64) PRIMARY KEY,
    type varchar(80) NOT NULL,
    received_at timestamptz NOT NULL
);
