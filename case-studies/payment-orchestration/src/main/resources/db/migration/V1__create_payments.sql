CREATE TABLE payments (
  id uuid PRIMARY KEY,
  owner_id varchar(32) NOT NULL,
  status varchar(16) NOT NULL,
  currency char(3) NOT NULL,
  amount_minor bigint NOT NULL,
  captured_minor bigint NOT NULL,
  refunded_minor bigint NOT NULL,
  version bigint NOT NULL,
  reconcile_attempts integer NOT NULL,
  manual_review boolean NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT payments_owner_chk CHECK (owner_id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT payments_status_chk CHECK (status IN (
    'CREATED', 'AUTH_PENDING', 'AUTHORIZED', 'CAPTURED', 'DECLINED', 'UNKNOWN', 'REFUNDED'
  )),
  CONSTRAINT payments_currency_chk CHECK (currency = 'USD'),
  CONSTRAINT payments_amount_chk CHECK (amount_minor BETWEEN 1 AND 1000000),
  CONSTRAINT payments_captured_chk CHECK (captured_minor >= 0 AND captured_minor <= amount_minor),
  CONSTRAINT payments_refunded_chk CHECK (refunded_minor >= 0 AND refunded_minor <= captured_minor),
  CONSTRAINT payments_version_chk CHECK (version >= 0),
  CONSTRAINT payments_reconcile_chk CHECK (reconcile_attempts >= 0)
);

CREATE INDEX payments_owner_idx ON payments (owner_id, created_at);
CREATE INDEX payments_unknown_idx ON payments (status, updated_at) WHERE status = 'UNKNOWN';

CREATE TABLE payment_attempts (
  id uuid PRIMARY KEY,
  payment_id uuid NOT NULL REFERENCES payments (id),
  action varchar(16) NOT NULL,
  provider_key varchar(80) NOT NULL,
  amount_minor bigint NOT NULL,
  outcome varchar(16) NOT NULL,
  created_at timestamptz NOT NULL,
  CONSTRAINT payment_attempts_amount_chk CHECK (amount_minor > 0),
  CONSTRAINT payment_attempts_action_chk CHECK (action IN ('AUTHORIZE', 'CAPTURE', 'REFUND', 'STATUS')),
  CONSTRAINT payment_attempts_outcome_chk CHECK (outcome IN (
    'AUTHORIZED', 'CAPTURED', 'REFUNDED', 'DECLINED', 'UNKNOWN', 'MISSING'
  ))
);

CREATE UNIQUE INDEX payment_attempts_provider_key_uidx ON payment_attempts (provider_key);

CREATE TABLE provider_operations (
  provider_key varchar(80) PRIMARY KEY,
  payment_id uuid NOT NULL,
  action varchar(16) NOT NULL,
  amount_minor bigint NOT NULL,
  status varchar(16) NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT provider_operations_action_chk CHECK (action IN ('AUTHORIZE', 'CAPTURE', 'REFUND')),
  CONSTRAINT provider_operations_status_chk CHECK (status IN ('AUTHORIZED', 'CAPTURED', 'REFUNDED', 'DECLINED')),
  CONSTRAINT provider_operations_amount_chk CHECK (amount_minor > 0)
);

CREATE TABLE idempotency_records (
  owner_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  response_status integer NOT NULL,
  response_body text NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (owner_id, action, idempotency_key),
  CONSTRAINT idempotency_action_chk CHECK (action IN ('CREATE', 'CAPTURE', 'REFUND')),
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

CREATE TABLE webhook_receipts (
  callback_id uuid PRIMARY KEY,
  payment_id uuid NOT NULL,
  received_at timestamptz NOT NULL
);
