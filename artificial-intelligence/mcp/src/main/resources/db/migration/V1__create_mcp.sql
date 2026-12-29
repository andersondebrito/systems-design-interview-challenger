CREATE TABLE tenants (
  id varchar(32) PRIMARY KEY,
  CONSTRAINT tenants_id_chk CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,31}$')
);

INSERT INTO tenants (id) VALUES ('tenant-north'), ('tenant-south');

CREATE TABLE tickets (
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  id varchar(32) NOT NULL,
  title varchar(80) NOT NULL,
  status varchar(16) NOT NULL,
  version bigint NOT NULL,
  acl varchar(32)[] NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (tenant_id, id),
  CONSTRAINT tickets_status_chk CHECK (status IN ('OPEN', 'IN_PROGRESS', 'DONE')),
  CONSTRAINT tickets_version_chk CHECK (version >= 1),
  CONSTRAINT tickets_acl_chk CHECK (cardinality(acl) BETWEEN 1 AND 8)
);

INSERT INTO tickets (tenant_id, id, title, status, version, acl, updated_at) VALUES
  ('tenant-north', 'north-1', 'Synthetic north ticket', 'OPEN', 1, ARRAY['admin-north', 'owner-north', 'reader-north'], timestamptz '2026-12-29T00:00:00Z'),
  ('tenant-north', 'north-secret', 'Synthetic north private ticket', 'OPEN', 1, ARRAY['admin-north'], timestamptz '2026-12-29T00:00:00Z'),
  ('tenant-south', 'south-1', 'Synthetic south ticket', 'OPEN', 1, ARRAY['admin-south', 'reader-south'], timestamptz '2026-12-29T00:00:00Z');

CREATE TABLE actions (
  id uuid PRIMARY KEY,
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  principal varchar(32) NOT NULL,
  tool_name varchar(64) NOT NULL,
  args_json varchar(1000) NOT NULL,
  args_hash varchar(64) NOT NULL,
  ticket_id varchar(32) NOT NULL,
  expected_version bigint NOT NULL,
  status varchar(16) NOT NULL,
  created_at timestamptz NOT NULL,
  CONSTRAINT actions_status_chk CHECK (status IN ('PROPOSED', 'APPROVED', 'APPLIED', 'DENIED')),
  CONSTRAINT actions_tool_chk CHECK (tool_name IN ('list_synthetic_tickets', 'propose_ticket_status_change', 'apply_ticket_status_change'))
);

CREATE TABLE approvals (
  action_id uuid PRIMARY KEY REFERENCES actions (id),
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  principal varchar(32) NOT NULL,
  tool_name varchar(64) NOT NULL,
  args_hash varchar(64) NOT NULL,
  expires_at timestamptz NOT NULL,
  used_at timestamptz NULL,
  created_at timestamptz NOT NULL
);

CREATE TABLE audit_events (
  id uuid PRIMARY KEY,
  tenant_id varchar(32) NOT NULL,
  actor varchar(32) NOT NULL,
  action varchar(64) NOT NULL,
  outcome varchar(32) NOT NULL,
  args_hash varchar(64) NULL,
  created_at timestamptz NOT NULL
);

CREATE INDEX audit_events_tenant_idx ON audit_events (tenant_id, created_at);
CREATE INDEX actions_tenant_idx ON actions (tenant_id, created_at);
