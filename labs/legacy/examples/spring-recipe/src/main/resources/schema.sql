CREATE TABLE IF NOT EXISTS operations (
  caller_id text NOT NULL,
  operation_key text NOT NULL,
  seat text NOT NULL,
  status text NOT NULL,
  PRIMARY KEY(caller_id,operation_key)
);
CREATE TABLE IF NOT EXISTS reservations (
  seat text PRIMARY KEY,
  caller_id text NOT NULL,
  operation_key text NOT NULL,
  FOREIGN KEY(caller_id,operation_key)
    REFERENCES operations(caller_id,operation_key)
);
CREATE TABLE IF NOT EXISTS outbox (
  event_id uuid PRIMARY KEY,
  seat text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  sent_at timestamptz
);
CREATE INDEX IF NOT EXISTS pending_outbox ON outbox(created_at) WHERE sent_at IS NULL;
