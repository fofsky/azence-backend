CREATE TABLE identity.push_tokens (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES identity.users (id),
    token varchar(200) NOT NULL,
    platform varchar(16) NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE UNIQUE INDEX push_tokens_token ON identity.push_tokens (token);
CREATE INDEX push_tokens_user ON identity.push_tokens (user_id);