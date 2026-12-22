-- Rollback manuel (Flyway sans down) :
-- DROP INDEX IF EXISTS notification.uq_deliveries_event_recipient_idem;
-- DROP INDEX IF EXISTS notification.idx_deliveries_envoy_message_id;
-- ALTER TABLE notification.deliveries DROP COLUMN IF EXISTS error_message, ...;

ALTER TABLE notification.deliveries
    ADD COLUMN IF NOT EXISTS azence_event varchar(64),
    ADD COLUMN IF NOT EXISTS template_slug varchar(128),
    ADD COLUMN IF NOT EXISTS template_version varchar(32),
    ADD COLUMN IF NOT EXISTS envoy_message_id varchar(128),
    ADD COLUMN IF NOT EXISTS idempotency_key_hash varchar(64),
    ADD COLUMN IF NOT EXISTS error_message varchar(500);

-- Backfill métier : ancien champ template = nom logique interne (otp, welcome, …).
UPDATE notification.deliveries
SET azence_event = template
WHERE azence_event IS NULL
  AND template IS NOT NULL
  AND btrim(template) <> '';

-- Pas de DELETE : conserver tout l'historique.
-- Pas de hash synthétique sur l'identifiant technique : idempotency_key_hash reste NULL sur l'historique.

DROP INDEX IF EXISTS notification.uq_deliveries_event_recipient_idem;

CREATE UNIQUE INDEX IF NOT EXISTS uq_deliveries_event_recipient_idem
    ON notification.deliveries (azence_event, recipient, idempotency_key_hash)
    WHERE idempotency_key_hash IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_deliveries_envoy_message_id
    ON notification.deliveries (envoy_message_id)
    WHERE envoy_message_id IS NOT NULL;