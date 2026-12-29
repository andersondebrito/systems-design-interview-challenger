CREATE TABLE drivers (
  id varchar(32) PRIMARY KEY,
  status varchar(16) NOT NULL,
  assigned_ride_id uuid NULL,
  offered_ride_id uuid NULL,
  offer_generation bigint NOT NULL DEFAULT 0,
  CONSTRAINT drivers_id_chk CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT drivers_status_chk CHECK (status IN ('AVAILABLE', 'OFFERED', 'ASSIGNED')),
  CONSTRAINT drivers_assigned_uidx UNIQUE (assigned_ride_id),
  CONSTRAINT drivers_offered_uidx UNIQUE (offered_ride_id)
);

CREATE TABLE driver_locations (
  driver_id varchar(32) PRIMARY KEY REFERENCES drivers (id),
  latitude double precision NOT NULL,
  longitude double precision NOT NULL,
  sequence bigint NOT NULL,
  recorded_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT locations_lat_chk CHECK (latitude BETWEEN -90 AND 90),
  CONSTRAINT locations_lon_chk CHECK (longitude BETWEEN -180 AND 180),
  CONSTRAINT locations_seq_chk CHECK (sequence >= 1)
);

CREATE TABLE rides (
  id uuid PRIMARY KEY,
  rider_id varchar(32) NOT NULL,
  status varchar(16) NOT NULL,
  pickup_lat double precision NOT NULL,
  pickup_lon double precision NOT NULL,
  offered_driver_id varchar(32) NULL REFERENCES drivers (id),
  assigned_driver_id varchar(32) NULL REFERENCES drivers (id),
  offer_generation bigint NOT NULL DEFAULT 0,
  offer_expires_at timestamptz NULL,
  request_expires_at timestamptz NOT NULL,
  version bigint NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT rides_status_chk CHECK (status IN (
    'REQUESTED', 'OFFERED', 'ASSIGNED', 'COMPLETED', 'CANCELLED', 'EXPIRED'
  )),
  CONSTRAINT rides_lat_chk CHECK (pickup_lat BETWEEN -90 AND 90),
  CONSTRAINT rides_lon_chk CHECK (pickup_lon BETWEEN -180 AND 180),
  CONSTRAINT rides_version_chk CHECK (version >= 1)
);

CREATE UNIQUE INDEX rides_one_offer_per_driver
  ON rides (offered_driver_id) WHERE status = 'OFFERED' AND offered_driver_id IS NOT NULL;
CREATE UNIQUE INDEX rides_one_assigned_per_driver
  ON rides (assigned_driver_id) WHERE status = 'ASSIGNED' AND assigned_driver_id IS NOT NULL;

CREATE INDEX rides_rider_time_idx ON rides (rider_id, created_at DESC, id DESC);
CREATE INDEX rides_status_expiry_idx ON rides (status, offer_expires_at, request_expires_at);

CREATE TABLE idempotency_records (
  actor_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  response_status integer NOT NULL,
  response_body text NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (actor_id, action, idempotency_key),
  CONSTRAINT idempotency_action_chk CHECK (action IN ('CREATE_RIDE', 'ACCEPT')),
  CONSTRAINT idempotency_key_chk CHECK (idempotency_key ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT idempotency_hash_chk CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE TABLE location_receipts (
  driver_id varchar(32) NOT NULL REFERENCES drivers (id),
  sequence bigint NOT NULL,
  accepted boolean NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (driver_id, sequence)
);

INSERT INTO drivers (id, status) VALUES
  ('driver-a', 'AVAILABLE'),
  ('driver-b', 'AVAILABLE'),
  ('driver-c', 'AVAILABLE');
