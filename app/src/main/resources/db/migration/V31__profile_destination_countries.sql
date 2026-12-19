CREATE TABLE provider.destination_countries (
    profile_id uuid NOT NULL REFERENCES provider.profiles (id) ON DELETE CASCADE,
    label      varchar(80) NOT NULL,
    PRIMARY KEY (profile_id, label)
);