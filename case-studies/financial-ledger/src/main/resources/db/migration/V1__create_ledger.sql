CREATE TABLE accounts (
  id varchar(32) PRIMARY KEY,
  owner_id varchar(32) NOT NULL,
  currency char(3) NOT NULL,
  account_type varchar(16) NOT NULL,
  CONSTRAINT accounts_id_chk CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT accounts_owner_chk CHECK (owner_id ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
  CONSTRAINT accounts_currency_chk CHECK (currency IN ('USD', 'EUR')),
  CONSTRAINT accounts_type_chk CHECK (account_type IN ('CASH', 'EQUITY'))
);

CREATE TABLE account_balances (
  account_id varchar(32) PRIMARY KEY REFERENCES accounts (id),
  balance_minor bigint NOT NULL,
  version bigint NOT NULL,
  CONSTRAINT account_balances_version_chk CHECK (version >= 0)
);

CREATE TABLE journals (
  id uuid PRIMARY KEY,
  source_id varchar(64) NOT NULL,
  actor_id varchar(32) NOT NULL,
  currency char(3) NOT NULL,
  reverses_journal_id uuid NULL REFERENCES journals (id),
  posted_at timestamptz NOT NULL,
  CONSTRAINT journals_source_chk CHECK (source_id ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT journals_currency_chk CHECK (currency IN ('USD', 'EUR'))
);

CREATE UNIQUE INDEX journals_source_uidx ON journals (source_id);
CREATE UNIQUE INDEX journals_reversal_uidx ON journals (reverses_journal_id) WHERE reverses_journal_id IS NOT NULL;

CREATE TABLE journal_entries (
  id uuid PRIMARY KEY,
  journal_id uuid NOT NULL REFERENCES journals (id),
  account_id varchar(32) NOT NULL REFERENCES accounts (id),
  amount_minor bigint NOT NULL,
  posted_at timestamptz NOT NULL,
  CONSTRAINT journal_entries_amount_chk CHECK (amount_minor <> 0 AND amount_minor BETWEEN -1000000 AND 1000000)
);

CREATE INDEX journal_entries_account_time_idx ON journal_entries (account_id, posted_at DESC, id DESC);

CREATE TABLE idempotency_records (
  actor_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  idempotency_key varchar(64) NOT NULL,
  request_hash char(64) NOT NULL,
  response_status integer NOT NULL,
  response_body text NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (actor_id, action, idempotency_key),
  CONSTRAINT idempotency_action_chk CHECK (action IN ('POST', 'REVERSE')),
  CONSTRAINT idempotency_key_chk CHECK (idempotency_key ~ '^[A-Za-z0-9._:-]{8,64}$'),
  CONSTRAINT idempotency_hash_chk CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE TABLE audit_log (
  id uuid PRIMARY KEY,
  actor_id varchar(32) NOT NULL,
  action varchar(16) NOT NULL,
  journal_id uuid NOT NULL,
  detail varchar(256) NOT NULL,
  created_at timestamptz NOT NULL
);

CREATE FUNCTION reject_ledger_mutation() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'posted ledger rows are immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER journals_immutable
  BEFORE UPDATE OR DELETE ON journals
  FOR EACH ROW EXECUTE FUNCTION reject_ledger_mutation();

CREATE TRIGGER journal_entries_immutable
  BEFORE UPDATE OR DELETE ON journal_entries
  FOR EACH ROW EXECUTE FUNCTION reject_ledger_mutation();

CREATE TRIGGER audit_log_immutable
  BEFORE UPDATE OR DELETE ON audit_log
  FOR EACH ROW EXECUTE FUNCTION reject_ledger_mutation();

CREATE FUNCTION assert_journal_balanced() RETURNS trigger AS $$
DECLARE
  total bigint;
  entry_count integer;
BEGIN
  SELECT COALESCE(SUM(amount_minor), 0), COUNT(*)
    INTO total, entry_count
    FROM journal_entries
   WHERE journal_id = NEW.journal_id;
  IF entry_count < 2 OR total <> 0 THEN
    RAISE EXCEPTION 'journal is unbalanced';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER journal_entries_balanced
  AFTER INSERT ON journal_entries
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION assert_journal_balanced();

INSERT INTO accounts (id, owner_id, currency, account_type) VALUES
  ('cash-a', 'owner-a', 'USD', 'CASH'),
  ('cash-b', 'owner-a', 'USD', 'CASH'),
  ('equity-a', 'owner-a', 'USD', 'EQUITY'),
  ('cash-c', 'owner-b', 'USD', 'CASH'),
  ('eur-a', 'owner-a', 'EUR', 'CASH');

INSERT INTO account_balances (account_id, balance_minor, version)
SELECT id, 0, 0 FROM accounts;
