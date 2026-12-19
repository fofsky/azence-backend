ALTER TABLE identity.shipper_profiles
    ADD COLUMN suspended boolean NOT NULL DEFAULT false,
    ADD COLUMN suspension_reason varchar(500);
