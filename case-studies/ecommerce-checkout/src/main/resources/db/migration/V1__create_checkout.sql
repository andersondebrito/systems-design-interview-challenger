CREATE SCHEMA checkout;
CREATE SCHEMA inventory;
CREATE SCHEMA payment;

CREATE TABLE checkout.catalog (
  sku varchar(32) PRIMARY KEY,
  title varchar(64) NOT NULL,
  unit_price_minor bigint NOT NULL,
  CONSTRAINT catalog_sku_chk CHECK (sku ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT catalog_price_chk CHECK (unit_price_minor > 0)
);

CREATE TABLE checkout.checkouts (
  id uuid PRIMARY KEY,
  owner_id varchar(32) NOT NULL,
  status varchar(32) NOT NULL,
  currency char(3) NOT NULL,
  total_minor bigint NOT NULL,
  version bigint NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  payment_deadline timestamptz NULL,
  CONSTRAINT checkouts_owner_chk CHECK (owner_id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT checkouts_status_chk CHECK (status IN (
    'NEW', 'RESERVING', 'RESERVED', 'PAYMENT_PENDING', 'COMPLETED',
    'COMPENSATING', 'CANCELLED', 'FAILED', 'RECONCILIATION_REQUIRED'
  )),
  CONSTRAINT checkouts_currency_chk CHECK (currency = 'USD'),
  CONSTRAINT checkouts_total_chk CHECK (total_minor > 0),
  CONSTRAINT checkouts_version_chk CHECK (version >= 0)
);

CREATE INDEX checkouts_owner_idx ON checkout.checkouts (owner_id, created_at);
CREATE INDEX checkouts_active_idx ON checkout.checkouts (status, updated_at)
  WHERE status IN ('NEW', 'RESERVING', 'RESERVED', 'PAYMENT_PENDING', 'COMPENSATING');

CREATE TABLE checkout.checkout_lines (
  checkout_id uuid NOT NULL REFERENCES checkout.checkouts (id),
  line_no integer NOT NULL,
  sku varchar(32) NOT NULL,
  quantity integer NOT NULL,
  unit_price_minor bigint NOT NULL,
  line_total_minor bigint NOT NULL,
  PRIMARY KEY (checkout_id, line_no),
  CONSTRAINT checkout_lines_qty_chk CHECK (quantity BETWEEN 1 AND 20),
  CONSTRAINT checkout_lines_price_chk CHECK (unit_price_minor > 0 AND line_total_minor > 0)
);

CREATE TABLE checkout.saga_steps (
  checkout_id uuid NOT NULL REFERENCES checkout.checkouts (id),
  step_name varchar(32) NOT NULL,
  step_id uuid NOT NULL,
  status varchar(16) NOT NULL,
  attempts integer NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (checkout_id, step_name),
  CONSTRAINT saga_steps_status_chk CHECK (status IN ('PENDING', 'STARTED', 'SUCCEEDED', 'FAILED', 'COMPENSATED')),
  CONSTRAINT saga_steps_attempts_chk CHECK (attempts >= 0)
);

CREATE TABLE checkout.idempotency_records (
  owner_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  response_status integer NOT NULL,
  response_body text NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (owner_id, action, idempotency_key),
  CONSTRAINT idempotency_action_chk CHECK (action IN ('CREATE', 'CANCEL', 'RECONCILE')),
  CONSTRAINT idempotency_key_chk CHECK (idempotency_key ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT idempotency_hash_chk CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE TABLE checkout.outbox (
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

CREATE INDEX checkout_outbox_unpublished_idx
  ON checkout.outbox (created_at, event_id) WHERE published_at IS NULL;

CREATE TABLE checkout.consumer_inbox (
  event_id uuid PRIMARY KEY,
  processed_at timestamptz NOT NULL
);

CREATE TABLE inventory.items (
  sku varchar(32) PRIMARY KEY,
  available integer NOT NULL,
  reserved integer NOT NULL,
  CONSTRAINT inventory_available_chk CHECK (available >= 0),
  CONSTRAINT inventory_reserved_chk CHECK (reserved >= 0)
);

CREATE TABLE inventory.reservations (
  reservation_id uuid PRIMARY KEY,
  checkout_id uuid NOT NULL,
  status varchar(16) NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT inventory_reservation_status_chk CHECK (status IN ('RESERVED', 'RELEASED'))
);

CREATE TABLE inventory.reservation_lines (
  reservation_id uuid NOT NULL REFERENCES inventory.reservations (reservation_id),
  sku varchar(32) NOT NULL,
  quantity integer NOT NULL,
  PRIMARY KEY (reservation_id, sku),
  CONSTRAINT inventory_reservation_qty_chk CHECK (quantity BETWEEN 1 AND 20)
);

CREATE TABLE payment.intents (
  intent_id uuid PRIMARY KEY,
  checkout_id uuid NOT NULL,
  amount_minor bigint NOT NULL,
  status varchar(16) NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT payment_amount_chk CHECK (amount_minor > 0),
  CONSTRAINT payment_status_chk CHECK (status IN ('CAPTURED', 'DECLINED', 'VOIDED'))
);

INSERT INTO checkout.catalog (sku, title, unit_price_minor) VALUES
  ('sku-notebook', 'Synthetic notebook', 1999),
  ('sku-pen', 'Synthetic pen', 250),
  ('sku-mug', 'Synthetic mug', 800);

INSERT INTO inventory.items (sku, available, reserved) VALUES
  ('sku-notebook', 10, 0),
  ('sku-pen', 2, 0),
  ('sku-mug', 5, 0);
