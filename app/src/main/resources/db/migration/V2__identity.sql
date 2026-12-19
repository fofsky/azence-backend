CREATE TABLE identity.users (
    id uuid PRIMARY KEY,
    email varchar(320) NOT NULL UNIQUE,
    role varchar(16) NOT NULL,
    provider_kind varchar(16),
    phone_country_iso varchar(2),
    phone varchar(32),
    created_at timestamptz NOT NULL
);

CREATE TABLE identity.credentials (
    user_id uuid PRIMARY KEY REFERENCES identity.users (id),
    password_hash varchar(100) NOT NULL
);

CREATE TABLE identity.otp_challenges (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES identity.users (id),
    code_hash varchar(100) NOT NULL,
    expires_at timestamptz NOT NULL,
    consumed_at timestamptz
);

CREATE TABLE identity.refresh_tokens (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES identity.users (id),
    token_hash varchar(64) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE INDEX idx_refresh_tokens_user_id ON identity.refresh_tokens (user_id);

CREATE TABLE identity.shipper_profiles (
    user_id uuid PRIMARY KEY REFERENCES identity.users (id),
    first_name varchar(80) NOT NULL,
    last_name varchar(80) NOT NULL,
    avatar_key varchar(255)
);

CREATE TABLE identity.shipper_addresses (
    user_id uuid PRIMARY KEY REFERENCES identity.users (id),
    street varchar(160) NOT NULL,
    city varchar(80) NOT NULL,
    state varchar(32) NOT NULL,
    zip varchar(10) NOT NULL
);
