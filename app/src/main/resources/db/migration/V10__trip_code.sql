ALTER TABLE logistics.trips
    ADD COLUMN trip_code uuid;

UPDATE logistics.trips
SET trip_code = gen_random_uuid()
WHERE trip_code IS NULL;

ALTER TABLE logistics.trips
    ALTER COLUMN trip_code SET NOT NULL;

ALTER TABLE logistics.trips
    ADD CONSTRAINT trips_trip_code_key UNIQUE (trip_code);
