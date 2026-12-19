CREATE TABLE identity.agency_travelers (
    id uuid PRIMARY KEY REFERENCES identity.users (id),
    agency_id uuid NOT NULL,
    full_name varchar(120) NOT NULL,
    login varchar(80) NOT NULL UNIQUE,
    id_document_number varchar(64),
    destination_country varchar(80) NOT NULL,
    active_trip_barcode varchar(64),
    status varchar(16) NOT NULL,
    mobile_access_enabled boolean NOT NULL,
    can_confirm_handover boolean NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE INDEX idx_agency_travelers_agency ON identity.agency_travelers (agency_id);
