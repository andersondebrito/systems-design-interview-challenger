CREATE TABLE assets (
  id uuid PRIMARY KEY,
  owner_id varchar(32) NOT NULL,
  title varchar(80) NOT NULL,
  content_type varchar(64) NOT NULL,
  declared_size_bytes integer NOT NULL,
  object_key varchar(160) NOT NULL,
  manifest_key varchar(160) NULL,
  status varchar(24) NOT NULL,
  version bigint NOT NULL,
  attempt_count integer NOT NULL,
  last_error varchar(128) NULL,
  upload_expires_at timestamptz NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  deleted_at timestamptz NULL,
  CONSTRAINT assets_owner_chk CHECK (owner_id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT assets_title_chk CHECK (char_length(title) BETWEEN 1 AND 80),
  CONSTRAINT assets_type_chk CHECK (content_type = 'video/mp4'),
  CONSTRAINT assets_size_chk CHECK (declared_size_bytes BETWEEN 1 AND 1048576),
  CONSTRAINT assets_status_chk CHECK (status IN (
    'PENDING_UPLOAD', 'PROCESSING', 'READY', 'FAILED', 'DELETED')),
  CONSTRAINT assets_version_chk CHECK (version >= 0),
  CONSTRAINT assets_attempt_chk CHECK (attempt_count >= 0),
  CONSTRAINT assets_object_key_uq UNIQUE (object_key)
);

CREATE INDEX assets_owner_idx ON assets (owner_id, created_at DESC, id DESC);
CREATE INDEX assets_status_idx ON assets (status, updated_at) WHERE status IN ('PROCESSING', 'FAILED');

CREATE TABLE asset_idempotency (
  owner_id varchar(32) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  asset_id uuid NOT NULL REFERENCES assets (id),
  created_at timestamptz NOT NULL,
  PRIMARY KEY (owner_id, idempotency_key),
  CONSTRAINT asset_idempotency_key_chk CHECK (idempotency_key ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT asset_idempotency_hash_chk CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE TABLE outbox (
  event_id uuid PRIMARY KEY,
  asset_id uuid NOT NULL REFERENCES assets (id),
  event_type varchar(32) NOT NULL,
  event_version integer NOT NULL,
  payload_json varchar(1024) NOT NULL,
  created_at timestamptz NOT NULL,
  published_at timestamptz NULL,
  CONSTRAINT outbox_type_chk CHECK (event_type IN (
    'asset.upload.completed', 'asset.ready', 'asset.failed', 'asset.deleted')),
  CONSTRAINT outbox_version_chk CHECK (event_version = 1)
);

CREATE INDEX outbox_unpublished_idx ON outbox (created_at, event_id) WHERE published_at IS NULL;

CREATE TABLE processed_jobs (
  asset_id uuid NOT NULL REFERENCES assets (id),
  job_version bigint NOT NULL,
  processed_at timestamptz NOT NULL,
  PRIMARY KEY (asset_id, job_version)
);
