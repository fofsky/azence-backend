CREATE TABLE payments.subscription_plans (
    code varchar(16) PRIMARY KEY,
    name text NOT NULL,
    amount_cents bigint NOT NULL CHECK (amount_cents > 0),
    currency char(3) NOT NULL,
    billing_interval varchar(16) NOT NULL CHECK (billing_interval IN ('month', 'year')),
    enabled boolean NOT NULL,
    stripe_product_id text,
    stripe_price_id text,
    CONSTRAINT subscription_plans_code_known CHECK (code IN ('MONTHLY', 'YEARLY'))
);

INSERT INTO payments.subscription_plans (code, name, amount_cents, currency, billing_interval, enabled)
VALUES
    ('MONTHLY', 'Abonnement mensuel', 4900, 'USD', 'month', true),
    ('YEARLY', 'Abonnement annuel', 58800, 'USD', 'year', true);
