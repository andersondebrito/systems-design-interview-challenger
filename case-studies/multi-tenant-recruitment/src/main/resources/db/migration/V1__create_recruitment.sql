CREATE TABLE tenants (
  id varchar(32) PRIMARY KEY,
  max_applications integer NOT NULL,
  CONSTRAINT tenants_id_chk CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT tenants_quota_chk CHECK (max_applications BETWEEN 1 AND 1000)
);

CREATE TABLE memberships (
  actor_id varchar(32) PRIMARY KEY,
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  role varchar(32) NOT NULL,
  CONSTRAINT memberships_actor_chk CHECK (actor_id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT memberships_role_chk CHECK (role IN ('RECRUITER', 'HIRING_MANAGER', 'TENANT_ADMIN'))
);

CREATE TABLE jobs (
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  id uuid NOT NULL,
  title varchar(64) NOT NULL,
  created_by varchar(32) NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (tenant_id, id),
  CONSTRAINT jobs_title_chk CHECK (title ~ '^[a-z0-9][a-z0-9-]{2,63}$')
);

CREATE TABLE candidates (
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  id varchar(32) NOT NULL,
  PRIMARY KEY (tenant_id, id),
  CONSTRAINT candidates_id_chk CHECK (id ~ '^[a-z0-9][a-z0-9-]{2,31}$')
);

CREATE TABLE applications (
  tenant_id varchar(32) NOT NULL,
  id uuid NOT NULL,
  job_id uuid NOT NULL,
  candidate_id varchar(32) NOT NULL,
  status varchar(16) NOT NULL,
  version bigint NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (tenant_id, id),
  CONSTRAINT applications_status_chk CHECK (status IN (
    'APPLIED', 'REVIEW', 'INTERVIEW', 'OFFER', 'HIRED', 'REJECTED'
  )),
  CONSTRAINT applications_version_chk CHECK (version >= 1),
  CONSTRAINT applications_job_fk FOREIGN KEY (tenant_id, job_id) REFERENCES jobs (tenant_id, id),
  CONSTRAINT applications_candidate_fk FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidates (tenant_id, id),
  CONSTRAINT applications_job_candidate_uidx UNIQUE (tenant_id, job_id, candidate_id)
);

CREATE INDEX applications_tenant_status_time_idx
  ON applications (tenant_id, status, created_at DESC, id DESC);
CREATE INDEX applications_tenant_time_idx
  ON applications (tenant_id, created_at DESC, id DESC);

CREATE TABLE application_history (
  tenant_id varchar(32) NOT NULL,
  id uuid NOT NULL,
  application_id uuid NOT NULL,
  from_status varchar(16) NULL,
  to_status varchar(16) NOT NULL,
  actor_id varchar(32) NOT NULL,
  version bigint NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (tenant_id, id),
  CONSTRAINT history_application_fk FOREIGN KEY (tenant_id, application_id)
    REFERENCES applications (tenant_id, id),
  CONSTRAINT history_to_status_chk CHECK (to_status IN (
    'APPLIED', 'REVIEW', 'INTERVIEW', 'OFFER', 'HIRED', 'REJECTED'
  ))
);

CREATE INDEX application_history_app_idx
  ON application_history (tenant_id, application_id, created_at, id);

CREATE TABLE idempotency_records (
  tenant_id varchar(32) NOT NULL,
  actor_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  response_status integer NOT NULL,
  response_body text NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (tenant_id, actor_id, action, idempotency_key),
  CONSTRAINT idempotency_action_chk CHECK (action IN ('CREATE_JOB', 'APPLY')),
  CONSTRAINT idempotency_key_chk CHECK (idempotency_key ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT idempotency_hash_chk CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE TABLE audit_log (
  id uuid PRIMARY KEY,
  tenant_id varchar(32) NOT NULL REFERENCES tenants (id),
  actor_id varchar(32) NOT NULL,
  action varchar(32) NOT NULL,
  resource_id varchar(64) NOT NULL,
  created_at timestamptz NOT NULL
);

CREATE INDEX audit_log_tenant_time_idx ON audit_log (tenant_id, created_at DESC, id DESC);

CREATE TABLE outbox (
  event_id uuid PRIMARY KEY,
  tenant_id varchar(32) NOT NULL,
  event_type varchar(64) NOT NULL,
  event_version integer NOT NULL,
  partition_key varchar(80) NOT NULL,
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

CREATE TABLE notifications (
  event_id uuid PRIMARY KEY,
  tenant_id varchar(32) NOT NULL,
  application_id uuid NOT NULL,
  status varchar(16) NOT NULL,
  created_at timestamptz NOT NULL
);

CREATE FUNCTION reject_audit_mutation() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'audit rows are immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_log_immutable
  BEFORE UPDATE OR DELETE ON audit_log
  FOR EACH ROW EXECUTE FUNCTION reject_audit_mutation();

INSERT INTO tenants (id, max_applications) VALUES
  ('tenant-north', 20),
  ('tenant-south', 20);

INSERT INTO memberships (actor_id, tenant_id, role) VALUES
  ('recruiter-north', 'tenant-north', 'RECRUITER'),
  ('manager-north', 'tenant-north', 'HIRING_MANAGER'),
  ('admin-north', 'tenant-north', 'TENANT_ADMIN'),
  ('recruiter-south', 'tenant-south', 'RECRUITER'),
  ('manager-south', 'tenant-south', 'HIRING_MANAGER'),
  ('admin-south', 'tenant-south', 'TENANT_ADMIN');

INSERT INTO candidates (tenant_id, id) VALUES
  ('tenant-north', 'cand-north-01'),
  ('tenant-north', 'cand-north-02'),
  ('tenant-north', 'cand-north-03'),
  ('tenant-south', 'cand-south-01'),
  ('tenant-south', 'cand-south-02');
