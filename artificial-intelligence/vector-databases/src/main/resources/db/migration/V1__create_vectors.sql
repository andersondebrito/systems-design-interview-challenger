CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE tenants (
  id varchar(32) PRIMARY KEY,
  CONSTRAINT tenants_id_chk CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,31}$')
);

INSERT INTO tenants (id) VALUES ('tenant-north'), ('tenant-south');

CREATE TABLE documents (
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  id uuid NOT NULL,
  source_id varchar(64) NOT NULL,
  version bigint NOT NULL,
  owner_id varchar(32) NOT NULL,
  title varchar(80) NOT NULL,
  body varchar(2000) NOT NULL,
  acl varchar(32)[] NOT NULL,
  deleted_at timestamptz NULL,
  embedding_model varchar(32) NOT NULL,
  embedding_version varchar(16) NOT NULL,
  embedding_dim integer NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (tenant_id, id),
  CONSTRAINT documents_version_chk CHECK (version >= 1),
  CONSTRAINT documents_dim_chk CHECK (embedding_dim = 8),
  CONSTRAINT documents_acl_chk CHECK (cardinality(acl) BETWEEN 1 AND 8)
);

CREATE UNIQUE INDEX documents_live_source_uidx
  ON documents (tenant_id, source_id)
  WHERE deleted_at IS NULL;

CREATE INDEX documents_tenant_owner_idx
  ON documents (tenant_id, owner_id)
  WHERE deleted_at IS NULL;

CREATE TABLE chunks (
  tenant_id varchar(32) NOT NULL,
  document_id uuid NOT NULL,
  chunk_id uuid NOT NULL,
  ordinal integer NOT NULL,
  body varchar(240) NOT NULL,
  source_id varchar(64) NOT NULL,
  version bigint NOT NULL,
  embedding vector(8) NOT NULL,
  embedding_model varchar(32) NOT NULL,
  embedding_version varchar(16) NOT NULL,
  embedding_dim integer NOT NULL,
  search_vector tsvector NOT NULL,
  PRIMARY KEY (tenant_id, chunk_id),
  CONSTRAINT chunks_document_fk FOREIGN KEY (tenant_id, document_id)
    REFERENCES documents (tenant_id, id),
  CONSTRAINT chunks_ordinal_chk CHECK (ordinal >= 0),
  CONSTRAINT chunks_dim_chk CHECK (embedding_dim = 8)
);

CREATE INDEX chunks_document_idx ON chunks (tenant_id, document_id);
CREATE INDEX chunks_search_idx ON chunks USING gin (search_vector);
CREATE INDEX chunks_embedding_hnsw_idx
  ON chunks USING hnsw (embedding vector_cosine_ops)
  WITH (m = 16, ef_construction = 64);
