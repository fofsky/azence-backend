CREATE TABLE logistics.trips (
    id uuid PRIMARY KEY,
    provider_id uuid NOT NULL,
    departure_city varchar(80) NOT NULL,
    destination_city varchar(80) NOT NULL,
    flight_date date NOT NULL,
    price_per_kg_cents bigint NOT NULL,
    remaining_kg numeric(10, 2) NOT NULL,
    deposit_address varchar(240) NOT NULL,
    status varchar(16) NOT NULL,
    provider_verified boolean NOT NULL DEFAULT false
);

CREATE TABLE logistics.trip_parcel_types (
    trip_id uuid NOT NULL REFERENCES logistics.trips (id),
    label varchar(80) NOT NULL,
    PRIMARY KEY (trip_id, label)
);

CREATE TABLE logistics.requests (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL REFERENCES logistics.trips (id),
    shipper_id uuid NOT NULL,
    content varchar(120) NOT NULL,
    weight_kg numeric(10, 2) NOT NULL,
    note varchar(300) NOT NULL,
    price_per_kg_cents bigint NOT NULL,
    amount_cents bigint,
    status varchar(16) NOT NULL
);

CREATE TABLE logistics.request_photos (
    request_id uuid NOT NULL REFERENCES logistics.requests (id),
    object_key varchar(255) NOT NULL,
    PRIMARY KEY (request_id, object_key)
);

CREATE TABLE logistics.shipments (
    id uuid PRIMARY KEY,
    request_id uuid NOT NULL UNIQUE REFERENCES logistics.requests (id),
    tracking_code varchar(32) NOT NULL UNIQUE,
    paid boolean NOT NULL,
    current_step varchar(16)
);

CREATE TABLE logistics.step_events (
    id uuid PRIMARY KEY,
    shipment_id uuid NOT NULL REFERENCES logistics.shipments (id),
    step varchar(16) NOT NULL,
    confirmed_at timestamptz NOT NULL
);

CREATE TABLE logistics.cities (
    id varchar(40) PRIMARY KEY,
    name varchar(80) NOT NULL UNIQUE,
    country varchar(80) NOT NULL,
    country_code varchar(2) NOT NULL,
    zone varchar(16) NOT NULL,
    sort_order integer NOT NULL
);

INSERT INTO logistics.cities (id, name, country, country_code, zone, sort_order) VALUES
    ('new-york', 'New York', 'États-Unis', 'us', 'usa', 1),
    ('newark', 'Newark', 'États-Unis', 'us', 'usa', 2),
    ('atlanta', 'Atlanta', 'États-Unis', 'us', 'usa', 3),
    ('boston', 'Boston', 'États-Unis', 'us', 'usa', 4),
    ('washington', 'Washington', 'États-Unis', 'us', 'usa', 5),
    ('houston', 'Houston', 'États-Unis', 'us', 'usa', 6),
    ('chicago', 'Chicago', 'États-Unis', 'us', 'usa', 7),
    ('miami', 'Miami', 'États-Unis', 'us', 'usa', 8),
    ('paris', 'Paris', 'France', 'fr', 'europe', 9),
    ('dakar', 'Dakar', 'Sénégal', 'sn', 'afrique', 10),
    ('abidjan', 'Abidjan', 'Côte d''Ivoire', 'ci', 'afrique', 11),
    ('douala', 'Douala', 'Cameroun', 'cm', 'afrique', 12),
    ('bamako', 'Bamako', 'Mali', 'ml', 'afrique', 13),
    ('conakry', 'Conakry', 'Guinée', 'gn', 'afrique', 14),
    ('lome', 'Lomé', 'Togo', 'tg', 'afrique', 15),
    ('ouagadougou', 'Ouagadougou', 'Burkina Faso', 'bf', 'afrique', 16),
    ('accra', 'Accra', 'Ghana', 'gh', 'afrique', 17),
    ('lagos', 'Lagos', 'Nigeria', 'ng', 'afrique', 18);
