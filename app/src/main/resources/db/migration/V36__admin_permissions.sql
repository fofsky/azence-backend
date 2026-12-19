ALTER TABLE identity.users
    ADD COLUMN super_admin boolean NOT NULL DEFAULT false,
    ADD COLUMN display_name varchar(160);

CREATE UNIQUE INDEX users_one_super_admin
    ON identity.users (super_admin)
    WHERE super_admin;

CREATE TABLE identity.admin_permissions (
    user_id uuid NOT NULL REFERENCES identity.users (id),
    permission varchar(64) NOT NULL,
    PRIMARY KEY (user_id, permission)
);
