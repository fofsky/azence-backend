CREATE TABLE notification.deliveries (
    id uuid PRIMARY KEY,
    template varchar(64) NOT NULL,
    recipient varchar(320) NOT NULL,
    status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE TABLE notification.contact_leads (
    id uuid PRIMARY KEY,
    name varchar(120) NOT NULL,
    email varchar(320) NOT NULL,
    subject varchar(160) NOT NULL,
    message text NOT NULL,
    created_at timestamptz NOT NULL
);
