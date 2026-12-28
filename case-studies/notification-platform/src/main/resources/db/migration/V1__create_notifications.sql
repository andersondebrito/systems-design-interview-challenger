CREATE TABLE templates (
  id varchar(32) NOT NULL,
  version integer NOT NULL,
  channel varchar(8) NOT NULL,
  body varchar(256) NOT NULL,
  required_keys varchar(128) NOT NULL,
  PRIMARY KEY (id, version, channel),
  CONSTRAINT templates_id_chk CHECK (id ~ '^[a-z][a-z0-9-]{0,31}$'),
  CONSTRAINT templates_version_chk CHECK (version >= 1),
  CONSTRAINT templates_channel_chk CHECK (channel IN ('EMAIL', 'SMS', 'PUSH'))
);

CREATE TABLE preferences (
  recipient varchar(64) NOT NULL,
  channel varchar(8) NOT NULL,
  opted_in boolean NOT NULL,
  PRIMARY KEY (recipient, channel),
  CONSTRAINT preferences_channel_chk CHECK (channel IN ('EMAIL', 'SMS', 'PUSH'))
);

CREATE TABLE notifications (
  id uuid PRIMARY KEY,
  owner_id varchar(32) NOT NULL,
  template_id varchar(32) NOT NULL,
  template_version integer NOT NULL,
  channel varchar(8) NOT NULL,
  recipient varchar(64) NOT NULL,
  payload_json varchar(1024) NOT NULL,
  status varchar(24) NOT NULL,
  version bigint NOT NULL,
  attempt_count integer NOT NULL,
  next_retry_at timestamptz NULL,
  last_error varchar(128) NULL,
  correlation_id varchar(64) NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT notifications_owner_chk CHECK (owner_id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT notifications_channel_chk CHECK (channel IN ('EMAIL', 'SMS', 'PUSH')),
  CONSTRAINT notifications_status_chk CHECK (status IN (
    'PENDING', 'PROCESSING', 'SENT', 'RETRY_SCHEDULED', 'FAILED', 'UNKNOWN')),
  CONSTRAINT notifications_version_chk CHECK (version >= 0),
  CONSTRAINT notifications_attempt_chk CHECK (attempt_count >= 0),
  CONSTRAINT notifications_template_fk FOREIGN KEY (template_id, template_version, channel)
    REFERENCES templates (id, version, channel)
);

CREATE INDEX notifications_retry_idx
  ON notifications (next_retry_at, id)
  WHERE status = 'RETRY_SCHEDULED';

CREATE INDEX notifications_processing_idx
  ON notifications (updated_at, id)
  WHERE status = 'PROCESSING';

CREATE TABLE idempotency_records (
  owner_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  response_status integer NOT NULL,
  response_body text NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (owner_id, action, idempotency_key),
  CONSTRAINT idempotency_action_chk CHECK (action IN ('CREATE', 'RETRY', 'REPLAY')),
  CONSTRAINT idempotency_key_chk CHECK (idempotency_key ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT idempotency_hash_chk CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE TABLE delivery_attempts (
  id uuid PRIMARY KEY,
  notification_id uuid NOT NULL REFERENCES notifications (id),
  attempt_no integer NOT NULL,
  outcome varchar(32) NOT NULL,
  provider_token varchar(64) NOT NULL,
  created_at timestamptz NOT NULL,
  CONSTRAINT delivery_attempts_no_chk CHECK (attempt_no >= 1),
  CONSTRAINT delivery_attempts_outcome_chk CHECK (outcome IN (
    'ACCEPTED', 'TRANSIENT', 'PERMANENT', 'TIMEOUT_AFTER_ACCEPT', 'OPTED_OUT')),
  UNIQUE (notification_id, attempt_no)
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

CREATE TABLE dead_letters (
  event_id uuid PRIMARY KEY,
  notification_id uuid NOT NULL REFERENCES notifications (id),
  reason varchar(128) NOT NULL,
  payload text NOT NULL,
  created_at timestamptz NOT NULL,
  replayed_at timestamptz NULL
);

CREATE TABLE retry_audit (
  id uuid PRIMARY KEY,
  notification_id uuid NOT NULL REFERENCES notifications (id),
  actor_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  created_at timestamptz NOT NULL,
  CONSTRAINT retry_audit_action_chk CHECK (action IN ('RETRY', 'REPLAY'))
);
