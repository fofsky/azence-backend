CREATE TABLE admin.disputes (
    id uuid PRIMARY KEY,
    kind varchar(32) NOT NULL,
    subject varchar(240) NOT NULL,
    summary varchar(500) NOT NULL,
    shipper_id uuid NOT NULL,
    provider_profile_id uuid NOT NULL,
    target_label varchar(240) NOT NULL,
    target_path varchar(240),
    status varchar(16) NOT NULL,
    decision varchar(32),
    refund_payer varchar(16),
    close_reason varchar(500),
    opened_at timestamptz NOT NULL
);

CREATE TABLE admin.dispute_notes (
    id uuid PRIMARY KEY,
    dispute_id uuid NOT NULL REFERENCES admin.disputes (id) ON DELETE CASCADE,
    author_label varchar(160) NOT NULL,
    body varchar(1000) NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE INDEX disputes_opened_at_idx ON admin.disputes (opened_at DESC);

CREATE TABLE admin.platform_settings (
    id uuid PRIMARY KEY,
    agencies_open boolean NOT NULL,
    trips_open boolean NOT NULL,
    promos_enabled boolean NOT NULL,
    disputes_enabled boolean NOT NULL,
    payments_enabled boolean NOT NULL,
    payouts_enabled boolean NOT NULL
);

INSERT INTO admin.platform_settings (
    id,
    agencies_open,
    trips_open,
    promos_enabled,
    disputes_enabled,
    payments_enabled,
    payouts_enabled
)
VALUES (
    '00000000-0000-0000-0000-000000000001',
    true,
    true,
    true,
    true,
    true,
    true
);