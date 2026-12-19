ALTER TABLE identity.users
    ADD COLUMN auth_status varchar(16) NOT NULL DEFAULT 'active',
    ADD COLUMN last_login_at timestamptz;

ALTER TABLE identity.users
    ADD CONSTRAINT users_auth_status_known CHECK (auth_status IN ('active', 'locked', 'suspended'));

UPDATE identity.users AS account
SET auth_status = 'suspended'
FROM identity.shipper_profiles AS profile
WHERE profile.user_id = account.id
  AND profile.suspended;

UPDATE identity.users AS account
SET auth_status = 'suspended'
FROM provider.profiles AS profile
WHERE profile.user_id = account.id
  AND profile.suspended;
