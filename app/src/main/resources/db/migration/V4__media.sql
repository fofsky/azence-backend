CREATE TABLE media.stored_objects (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL,
    purpose varchar(32) NOT NULL,
    object_key varchar(255) NOT NULL UNIQUE,
    content_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL,
    completed_at timestamptz
);
