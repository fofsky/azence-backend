CREATE TABLE messaging.threads (
    id uuid PRIMARY KEY,
    subject_type varchar(16) NOT NULL,
    subject_id uuid NOT NULL,
    UNIQUE (subject_type, subject_id)
);

CREATE TABLE messaging.messages (
    id uuid PRIMARY KEY,
    thread_id uuid NOT NULL REFERENCES messaging.threads (id),
    author_role varchar(16) NOT NULL,
    author_id uuid NOT NULL,
    body varchar(500) NOT NULL,
    image_key varchar(255),
    sent_at timestamptz NOT NULL
);

CREATE TABLE messaging.thread_participants (
    thread_id uuid NOT NULL REFERENCES messaging.threads (id),
    user_id uuid NOT NULL,
    role varchar(16) NOT NULL,
    PRIMARY KEY (thread_id, user_id)
);
