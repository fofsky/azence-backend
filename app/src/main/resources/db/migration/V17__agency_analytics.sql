-- Existing requests have no creation time. The trip flight date is the only
-- historical anchor, so older rows are counted on that day.
ALTER TABLE logistics.requests
    ADD COLUMN created_at timestamptz;

UPDATE logistics.requests AS r
SET created_at = (t.flight_date::timestamp AT TIME ZONE 'UTC')
FROM logistics.trips AS t
WHERE t.id = r.trip_id
  AND r.created_at IS NULL;

ALTER TABLE logistics.requests
    ALTER COLUMN created_at SET NOT NULL;

ALTER TABLE logistics.requests
    ALTER COLUMN created_at SET DEFAULT now();

ALTER TABLE logistics.shipments
    ADD COLUMN paid_at timestamptz;

UPDATE logistics.shipments AS s
SET paid_at = COALESCE(
    (SELECT MIN(e.confirmed_at) FROM logistics.step_events AS e WHERE e.shipment_id = s.id),
    (
        SELECT (t.flight_date::timestamp AT TIME ZONE 'UTC')
        FROM logistics.requests AS r
        JOIN logistics.trips AS t ON t.id = r.trip_id
        WHERE r.id = s.request_id
    )
)
WHERE s.paid = true
  AND s.paid_at IS NULL;

CREATE TABLE provider.shop_views (
    id uuid PRIMARY KEY,
    profile_id uuid NOT NULL REFERENCES provider.profiles (id),
    viewed_at timestamptz NOT NULL
);

CREATE INDEX shop_views_profile_viewed_at_idx
    ON provider.shop_views (profile_id, viewed_at);

CREATE TABLE provider.reviews (
    id uuid PRIMARY KEY,
    profile_id uuid NOT NULL REFERENCES provider.profiles (id),
    author_user_id uuid NOT NULL,
    author_label varchar(80) NOT NULL,
    rating smallint NOT NULL,
    comment varchar(500) NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT reviews_rating_range CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT reviews_profile_author_unique UNIQUE (profile_id, author_user_id)
);

CREATE INDEX reviews_profile_created_at_idx
    ON provider.reviews (profile_id, created_at);
