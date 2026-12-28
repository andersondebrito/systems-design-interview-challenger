CREATE TABLE jobs (
  id UUID PRIMARY KEY,
  owner_id TEXT NOT NULL,
  job_type TEXT NOT NULL CHECK (job_type IN ('SYNTHETIC_REPORT')),
  schedule_kind TEXT NOT NULL CHECK (schedule_kind IN ('ONE_TIME', 'FIXED_INTERVAL')),
  run_at TIMESTAMPTZ,
  interval_seconds INTEGER,
  max_occurrences INTEGER,
  misfire_policy TEXT NOT NULL CHECK (misfire_policy IN ('COALESCE', 'CATCH_UP')),
  catch_up_limit INTEGER NOT NULL CHECK (catch_up_limit BETWEEN 1 AND 5),
  payload TEXT NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('ACTIVE', 'PAUSED', 'COMPLETED')),
  next_due TIMESTAMPTZ,
  occurrence_count INTEGER NOT NULL DEFAULT 0 CHECK (occurrence_count >= 0),
  correlation_id TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CHECK (
    (schedule_kind = 'ONE_TIME' AND run_at IS NOT NULL AND interval_seconds IS NULL AND max_occurrences IS NULL)
    OR (schedule_kind = 'FIXED_INTERVAL' AND run_at IS NOT NULL AND interval_seconds BETWEEN 60 AND 86400
        AND max_occurrences BETWEEN 1 AND 24)
  )
);

CREATE INDEX jobs_due_idx ON jobs (status, next_due);

CREATE TABLE job_runs (
  id UUID PRIMARY KEY,
  job_id UUID NOT NULL REFERENCES jobs (id),
  occurrence_number INTEGER NOT NULL CHECK (occurrence_number >= 1),
  scheduled_for TIMESTAMPTZ NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED', 'RETRY_SCHEDULED')),
  attempt INTEGER NOT NULL DEFAULT 0 CHECK (attempt >= 0),
  fencing_generation BIGINT NOT NULL DEFAULT 0 CHECK (fencing_generation >= 0),
  lease_owner TEXT,
  lease_expires_at TIMESTAMPTZ,
  next_attempt_at TIMESTAMPTZ,
  last_error TEXT,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  UNIQUE (job_id, scheduled_for),
  UNIQUE (job_id, occurrence_number)
);

CREATE INDEX job_runs_claim_idx ON job_runs (status, next_attempt_at, lease_expires_at);

CREATE TABLE job_effects (
  run_id UUID PRIMARY KEY REFERENCES job_runs (id),
  job_id UUID NOT NULL REFERENCES jobs (id),
  fencing_generation BIGINT NOT NULL,
  worker_id TEXT NOT NULL,
  result_digest TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE idempotency_records (
  owner_id TEXT NOT NULL,
  action TEXT NOT NULL,
  idempotency_key TEXT NOT NULL,
  request_hash TEXT NOT NULL,
  response_status INTEGER NOT NULL,
  response_body TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (owner_id, action, idempotency_key)
);

CREATE TABLE job_events (
  event_id UUID PRIMARY KEY,
  event_type TEXT NOT NULL,
  event_version INTEGER NOT NULL CHECK (event_version = 1),
  occurred_at TIMESTAMPTZ NOT NULL,
  correlation_id TEXT NOT NULL,
  job_id UUID NOT NULL REFERENCES jobs (id),
  run_id UUID,
  status TEXT NOT NULL
);

CREATE INDEX job_events_job_idx ON job_events (job_id, occurred_at);
