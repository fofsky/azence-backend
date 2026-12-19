ALTER TABLE logistics.cities
    ADD COLUMN active boolean NOT NULL DEFAULT true;

UPDATE logistics.cities
SET active = false
WHERE zone = 'europe';