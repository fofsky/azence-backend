CREATE TABLE logistics.handovers (
    shipment_id uuid PRIMARY KEY REFERENCES logistics.shipments (id),
    status varchar(24) NOT NULL,
    mode varchar(24) NOT NULL,
    recipient_pin varchar(6) NOT NULL,
    proof_note varchar(200),
    arrived_at timestamptz,
    handed_over_at timestamptz
);
