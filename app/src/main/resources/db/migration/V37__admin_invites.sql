CREATE TABLE identity.admin_invites (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES identity.users (id),
    token_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    consumed_at timestamptz
);

CREATE UNIQUE INDEX admin_invites_token_hash ON identity.admin_invites (token_hash);
CREATE INDEX admin_invites_user ON identity.admin_invites (user_id);
