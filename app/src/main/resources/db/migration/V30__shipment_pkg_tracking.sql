ALTER TABLE logistics.shipments
    ALTER COLUMN tracking_code TYPE varchar(40);

UPDATE logistics.shipments
SET tracking_code = 'PKG_' || REPLACE(id::text, '-', '')
WHERE tracking_code IS NULL
   OR tracking_code NOT LIKE 'PKG\_%' ESCAPE '\';

UPDATE admin.disputes d
SET target_path = '/shipments/PKG_' || REPLACE(s.id::text, '-', '')
FROM logistics.shipment_disputes sd
         INNER JOIN logistics.shipments s ON s.id = sd.shipment_id
WHERE d.shipment_dispute_id = sd.id
  AND d.kind = 'blocked_parcel';