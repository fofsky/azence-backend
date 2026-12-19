CREATE SCHEMA IF NOT EXISTS admin;

CREATE TABLE admin.journal_entries (
    id uuid PRIMARY KEY,
    occurred_at timestamptz NOT NULL,
    operator_label varchar(160) NOT NULL,
    action varchar(32) NOT NULL,
    target_label varchar(240) NOT NULL,
    target_path varchar(240)
);

CREATE INDEX journal_entries_occurred_at_idx ON admin.journal_entries (occurred_at DESC);