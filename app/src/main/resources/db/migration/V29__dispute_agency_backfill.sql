UPDATE admin.disputes d
SET
    shipment_dispute_id = COALESCE(d.shipment_dispute_id, sd.id),
    agency_resolved_at = COALESCE(d.agency_resolved_at, sd.updated_at),
    agency_closure_motif = COALESCE(NULLIF(BTRIM(sd.closure_motif), ''), d.agency_closure_motif),
    agency_refund_amount_cents = COALESCE(sd.refunded_amount_cents, d.agency_refund_amount_cents),
    status = CASE
        WHEN d.status = 'closed' THEN 'closed'
        WHEN d.status = 'progress' THEN 'progress'
        ELSE 'agency_resolved'
    END,
    admin_oversight_until = CASE
        WHEN d.status = 'closed' THEN d.admin_oversight_until
        WHEN d.status = 'progress' THEN d.admin_oversight_until
        WHEN d.admin_oversight_until IS NOT NULL THEN d.admin_oversight_until
        ELSE sd.updated_at + interval '7 days'
    END
FROM logistics.shipment_disputes sd
WHERE d.id = sd.id
  AND sd.status = 'RESOLVED';