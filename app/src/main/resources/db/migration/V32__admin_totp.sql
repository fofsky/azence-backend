ALTER TABLE identity.credentials
    ADD COLUMN totp_secret varchar(128),
    ADD COLUMN totp_enabled boolean NOT NULL DEFAULT false;

ALTER TABLE identity.users
    ADD COLUMN last_logout_at timestamptz;
