CREATE TABLE payments.promo_codes (
    id uuid PRIMARY KEY,
    code varchar(32) NOT NULL UNIQUE,
    kind varchar(16) NOT NULL,
    value numeric(12, 2) NOT NULL,
    limit_type varchar(16) NOT NULL,
    max_uses integer,
    expires_at date,
    email varchar(255),
    active boolean NOT NULL,
    used_count integer NOT NULL,
    stripe_coupon_id varchar(64) NOT NULL,
    stripe_promotion_code_id varchar(64) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL
);

CREATE TABLE payments.provider_promos (
    id uuid PRIMARY KEY,
    provider_id uuid NOT NULL UNIQUE,
    promo_id uuid NOT NULL REFERENCES payments.promo_codes (id),
    status varchar(16) NOT NULL,
    fee_waived boolean NOT NULL,
    subscription_applied boolean NOT NULL,
    created_at timestamptz NOT NULL,
    granted_at timestamptz
);

CREATE INDEX idx_provider_promos_promo_id ON payments.provider_promos (promo_id);
