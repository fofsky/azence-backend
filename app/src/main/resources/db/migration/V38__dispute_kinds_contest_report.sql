ALTER TABLE logistics.requests
    ADD COLUMN IF NOT EXISTS refusal_reason varchar(500);

CREATE TABLE logistics.request_contests (
    id uuid PRIMARY KEY,
    request_id uuid NOT NULL UNIQUE REFERENCES logistics.requests (id),
    shipper_id uuid NOT NULL,
    explanation text NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE TABLE messaging.message_reports (
    id uuid PRIMARY KEY,
    message_id uuid NOT NULL,
    thread_id uuid NOT NULL,
    reporter_user_id uuid NOT NULL,
    reason varchar(500) NOT NULL,
    created_at timestamptz NOT NULL,
    UNIQUE (message_id, reporter_user_id)
);

ALTER TABLE admin.disputes
    ADD COLUMN IF NOT EXISTS contested_request_id uuid,
    ADD COLUMN IF NOT EXISTS reported_message_id uuid;

CREATE UNIQUE INDEX IF NOT EXISTS disputes_contested_request_id_uidx
    ON admin.disputes (contested_request_id)
    WHERE contested_request_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS disputes_reported_message_id_uidx
    ON admin.disputes (reported_message_id)
    WHERE reported_message_id IS NOT NULL;