CREATE TABLE tenants (
  id varchar(32) PRIMARY KEY,
  CONSTRAINT tenants_id_chk CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,31}$')
);

INSERT INTO tenants (id) VALUES ('tenant-north'), ('tenant-south');

CREATE TABLE accepted_events (
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  event_id uuid NOT NULL,
  event_type varchar(16) NOT NULL,
  occurred_at timestamptz NOT NULL,
  accepted_at timestamptz NOT NULL,
  PRIMARY KEY (tenant_id, event_id),
  CONSTRAINT accepted_type_chk CHECK (event_type IN ('PAGE_VIEW', 'CLICK', 'PURCHASE'))
);

CREATE INDEX accepted_events_tenant_time_idx
  ON accepted_events (tenant_id, occurred_at, event_id);

CREATE TABLE outbox (
  event_id uuid PRIMARY KEY,
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  partition_key varchar(32) NOT NULL,
  payload varchar(8192) NOT NULL,
  created_at timestamptz NOT NULL,
  published_at timestamptz NULL,
  last_error varchar(256) NULL
);

CREATE INDEX outbox_unpublished_idx
  ON outbox (created_at, event_id)
  WHERE published_at IS NULL;

CREATE TABLE consumer_inbox (
  event_id uuid PRIMARY KEY,
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  processed_at timestamptz NOT NULL,
  outcome varchar(16) NOT NULL,
  CONSTRAINT inbox_outcome_chk CHECK (outcome IN ('APPLIED', 'LATE', 'INVALID'))
);

CREATE TABLE window_aggregates (
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  event_type varchar(16) NOT NULL,
  window_start timestamptz NOT NULL,
  window_end timestamptz NOT NULL,
  event_count bigint NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (tenant_id, event_type, window_start),
  CONSTRAINT aggregates_type_chk CHECK (event_type IN ('PAGE_VIEW', 'CLICK', 'PURCHASE')),
  CONSTRAINT aggregates_count_chk CHECK (event_count >= 0),
  CONSTRAINT aggregates_window_chk CHECK (window_end > window_start)
);

CREATE INDEX window_aggregates_query_idx
  ON window_aggregates (tenant_id, window_start, event_type);

CREATE TABLE partition_watermarks (
  partition_id integer PRIMARY KEY,
  watermark timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT watermarks_partition_chk CHECK (partition_id >= 0)
);

CREATE TABLE late_events (
  event_id uuid PRIMARY KEY,
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  event_type varchar(16) NOT NULL,
  occurred_at timestamptz NOT NULL,
  watermark timestamptz NOT NULL,
  quarantined_at timestamptz NOT NULL
);

CREATE INDEX late_events_tenant_time_idx
  ON late_events (tenant_id, quarantined_at);

CREATE TABLE dead_letters (
  id uuid PRIMARY KEY,
  payload varchar(8192) NOT NULL,
  reason varchar(64) NOT NULL,
  recorded_at timestamptz NOT NULL
);

CREATE INDEX dead_letters_time_idx ON dead_letters (recorded_at);
