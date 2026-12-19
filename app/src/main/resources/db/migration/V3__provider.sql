CREATE TABLE provider.profiles (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL UNIQUE,
    kind varchar(16) NOT NULL,
    display_name varchar(160) NOT NULL,
    bio text,
    cover_key varchar(255),
    verification_status varchar(16) NOT NULL,
    rating numeric(2, 1),
    review_count integer,
    completed_deliveries integer NOT NULL DEFAULT 0,
    phone_public boolean NOT NULL DEFAULT false,
    phone varchar(20)
);

CREATE TABLE provider.verification_cases (
    id uuid PRIMARY KEY,
    profile_id uuid NOT NULL REFERENCES provider.profiles (id),
    status varchar(16) NOT NULL,
    rejection_reason varchar(500)
);

CREATE TABLE provider.documents (
    id uuid PRIMARY KEY,
    case_id uuid NOT NULL REFERENCES provider.verification_cases (id),
    object_key varchar(255) NOT NULL,
    purpose varchar(32) NOT NULL
);

CREATE TABLE provider.drop_off_points (
    profile_id uuid NOT NULL REFERENCES provider.profiles (id),
    label varchar(160) NOT NULL,
    PRIMARY KEY (profile_id, label)
);
