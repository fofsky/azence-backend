ALTER TABLE admin.disputes
    ADD COLUMN shipment_dispute_id uuid,
    ADD COLUMN agency_resolved_at timestamptz,
    ADD COLUMN agency_closure_motif varchar(500),
    ADD COLUMN agency_refund_amount_cents bigint,
    ADD COLUMN admin_oversight_until timestamptz;

ALTER TABLE admin.disputes
    ALTER COLUMN status TYPE varchar(20);

UPDATE admin.disputes
SET shipment_dispute_id = id
WHERE kind = 'blocked_parcel'
  AND shipment_dispute_id IS NULL;