CREATE TABLE logistics.provider_reports (
    id uuid PRIMARY KEY,
    provider_profile_id uuid NOT NULL REFERENCES provider.profiles (id),
    reporter_user_id uuid NOT NULL,
    reason_code varchar(64) NOT NULL,
    explanation text NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE INDEX provider_reports_provider_created_idx
    ON logistics.provider_reports (provider_profile_id, created_at DESC);

CREATE INDEX provider_reports_reporter_provider_created_idx
    ON logistics.provider_reports (provider_profile_id, reporter_user_id, created_at DESC);

CREATE TABLE logistics.shipper_blocked_providers (
    shipper_user_id uuid NOT NULL,
    provider_profile_id uuid NOT NULL REFERENCES provider.profiles (id),
    created_at timestamptz NOT NULL,
    PRIMARY KEY (shipper_user_id, provider_profile_id)
);

CREATE TABLE logistics.provider_report_threshold_state (
    provider_profile_id uuid PRIMARY KEY REFERENCES provider.profiles (id),
    warning_sent_at timestamptz,
    auto_suspended_at timestamptz
);