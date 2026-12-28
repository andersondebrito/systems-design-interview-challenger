CREATE TABLE slots (
  id uuid PRIMARY KEY,
  resource_name varchar(64) NOT NULL,
  starts_at timestamptz NOT NULL,
  ends_at timestamptz NOT NULL,
  CONSTRAINT slots_resource_chk CHECK (resource_name ~ '^[a-z0-9][a-z0-9-]{0,63}$'),
  CONSTRAINT slots_window_chk CHECK (ends_at > starts_at)
);

CREATE TABLE reservations (
  id uuid PRIMARY KEY,
  slot_id uuid NOT NULL REFERENCES slots (id),
  owner_id varchar(32) NOT NULL,
  status varchar(16) NOT NULL,
  version bigint NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  expires_at timestamptz NOT NULL,
  CONSTRAINT reservations_owner_chk CHECK (owner_id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT reservations_status_chk CHECK (status IN ('HELD', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
  CONSTRAINT reservations_version_chk CHECK (version >= 0)
);

CREATE UNIQUE INDEX reservations_one_active_slot_uidx
  ON reservations (slot_id)
  WHERE status IN ('HELD', 'CONFIRMED');

CREATE INDEX reservations_expiry_idx
  ON reservations (expires_at)
  WHERE status = 'HELD';

CREATE TABLE idempotency_records (
  owner_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  response_status integer NOT NULL,
  response_body text NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (owner_id, action, idempotency_key),
  CONSTRAINT idempotency_action_chk CHECK (action IN ('CREATE', 'CONFIRM', 'CANCEL')),
  CONSTRAINT idempotency_key_chk CHECK (idempotency_key ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT idempotency_hash_chk CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE TABLE outbox (
  event_id uuid PRIMARY KEY,
  event_type varchar(64) NOT NULL,
  event_version integer NOT NULL,
  aggregate_id uuid NOT NULL,
  partition_key varchar(64) NOT NULL,
  payload text NOT NULL,
  created_at timestamptz NOT NULL,
  published_at timestamptz NULL,
  attempts integer NOT NULL DEFAULT 0,
  last_error varchar(256) NULL,
  CONSTRAINT outbox_version_chk CHECK (event_version >= 1),
  CONSTRAINT outbox_attempts_chk CHECK (attempts >= 0)
);

CREATE INDEX outbox_unpublished_idx ON outbox (created_at, event_id) WHERE published_at IS NULL;

CREATE TABLE consumer_inbox (
  event_id uuid PRIMARY KEY,
  processed_at timestamptz NOT NULL
);

CREATE TABLE slot_projections (
  slot_id uuid PRIMARY KEY REFERENCES slots (id),
  reservation_id uuid NULL,
  status varchar(16) NOT NULL,
  last_event_id uuid NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT slot_projections_status_chk CHECK (status IN ('AVAILABLE', 'HELD', 'CONFIRMED'))
);
