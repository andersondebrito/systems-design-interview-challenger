CREATE TABLE links (
  code varchar(32) PRIMARY KEY,
  owner_id varchar(64) NOT NULL,
  destination varchar(2048) NOT NULL,
  status varchar(16) NOT NULL,
  version bigint NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  expires_at timestamptz NULL,
  CONSTRAINT links_owner_chk CHECK (owner_id ~ '^[a-z0-9][a-z0-9-]{0,63}$'),
  CONSTRAINT links_code_chk CHECK (code ~ '^[A-Za-z0-9_-]{1,32}$'),
  CONSTRAINT links_destination_len_chk CHECK (char_length(destination) BETWEEN 1 AND 2048),
  CONSTRAINT links_status_chk CHECK (status IN ('ACTIVE', 'RETIRED')),
  CONSTRAINT links_version_chk CHECK (version >= 0)
);

CREATE INDEX links_owner_created_code_idx ON links (owner_id, created_at DESC, code DESC);
CREATE INDEX links_expires_at_idx ON links (expires_at) WHERE expires_at IS NOT NULL;

CREATE TABLE creation_idempotency (
  owner_id varchar(64) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  code varchar(32) NOT NULL REFERENCES links (code),
  created_at timestamptz NOT NULL,
  PRIMARY KEY (owner_id, idempotency_key),
  CONSTRAINT creation_idempotency_key_chk CHECK (idempotency_key ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT creation_idempotency_hash_chk CHECK (request_hash ~ '^[0-9a-f]{64}$')
);
