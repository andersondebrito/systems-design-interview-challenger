CREATE TABLE accounts (
  username TEXT PRIMARY KEY,
  tenant_id TEXT NOT NULL,
  role TEXT NOT NULL CHECK (role IN ('EDITOR', 'READER', 'OPERATOR')),
  CHECK (username ~ '^[a-z][a-z0-9-]{1,31}$'),
  CHECK (tenant_id ~ '^[a-z][a-z0-9-]{1,31}$')
);

CREATE TABLE products (
  id UUID PRIMARY KEY,
  tenant_id TEXT NOT NULL,
  sku TEXT NOT NULL,
  name TEXT NOT NULL CHECK (char_length(name) BETWEEN 1 AND 120),
  description TEXT NOT NULL CHECK (char_length(description) BETWEEN 1 AND 500),
  category TEXT NOT NULL CHECK (category ~ '^[a-z][a-z0-9-]{1,31}$'),
  price_cents INT NOT NULL CHECK (price_cents >= 0),
  visibility TEXT NOT NULL CHECK (visibility IN ('PUBLIC', 'TENANT')),
  version BIGINT NOT NULL CHECK (version >= 1),
  deleted_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  UNIQUE (tenant_id, sku)
);

CREATE INDEX products_tenant_updated_idx ON products (tenant_id, updated_at DESC, id DESC);

CREATE TABLE product_idempotency (
  tenant_id TEXT NOT NULL,
  idempotency_key TEXT NOT NULL,
  product_id UUID NOT NULL REFERENCES products (id),
  request_hash TEXT NOT NULL,
  PRIMARY KEY (tenant_id, idempotency_key)
);

CREATE TABLE projection_state (
  product_id UUID PRIMARY KEY,
  applied_version BIGINT NOT NULL CHECK (applied_version >= 1),
  tombstone BOOLEAN NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE outbox (
  event_id UUID PRIMARY KEY,
  product_id UUID NOT NULL,
  partition_key TEXT NOT NULL,
  payload TEXT NOT NULL,
  published_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX outbox_unpublished_idx ON outbox (created_at) WHERE published_at IS NULL;

CREATE TABLE consumer_inbox (
  event_id UUID PRIMARY KEY,
  processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE dead_letters (
  event_id UUID PRIMARY KEY,
  product_id UUID,
  reason TEXT NOT NULL,
  payload TEXT NOT NULL,
  attempts INT NOT NULL CHECK (attempts >= 1),
  created_at TIMESTAMPTZ NOT NULL,
  replayed_at TIMESTAMPTZ
);

CREATE TABLE reindex_runs (
  id UUID PRIMARY KEY,
  source_alias TEXT NOT NULL,
  target_index TEXT NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('RUNNING', 'SWAPPED', 'FAILED')),
  watermark TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL,
  finished_at TIMESTAMPTZ
);

INSERT INTO accounts (username, tenant_id, role) VALUES
  ('editor-a', 'tenant-a', 'EDITOR'),
  ('reader-a', 'tenant-a', 'READER'),
  ('editor-b', 'tenant-b', 'EDITOR'),
  ('reader-b', 'tenant-b', 'READER'),
  ('operator', 'tenant-a', 'OPERATOR');
