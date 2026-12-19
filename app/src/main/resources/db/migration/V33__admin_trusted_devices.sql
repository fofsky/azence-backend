CREATE TABLE identity.admin_trusted_devices (
    user_id uuid NOT NULL REFERENCES identity.users (id),
    device_id varchar(64) NOT NULL,
    last_logout_at timestamptz,
    PRIMARY KEY (user_id, device_id)
);
