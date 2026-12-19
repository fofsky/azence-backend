CREATE TABLE logistics.shipment_disputes (
    id uuid PRIMARY KEY,
    shipment_id uuid NOT NULL UNIQUE,
    shipper_id uuid NOT NULL,
    provider_id uuid NOT NULL,
    reason varchar(32) NOT NULL,
    explanation varchar(2000) NOT NULL,
    status varchar(16) NOT NULL,
    closure_motif varchar(500),
    refunded_amount_cents bigint,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX shipment_disputes_provider_created_idx
    ON logistics.shipment_disputes (provider_id, created_at DESC);
