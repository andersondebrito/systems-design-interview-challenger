CREATE TABLE conversations (
  id UUID PRIMARY KEY,
  pair_key TEXT NOT NULL UNIQUE,
  next_sequence BIGINT NOT NULL DEFAULT 0 CHECK (next_sequence >= 0),
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE conversation_members (
  conversation_id UUID NOT NULL REFERENCES conversations (id),
  member_id TEXT NOT NULL,
  read_sequence BIGINT NOT NULL DEFAULT 0 CHECK (read_sequence >= 0),
  PRIMARY KEY (conversation_id, member_id)
);

CREATE TABLE messages (
  id UUID PRIMARY KEY,
  conversation_id UUID NOT NULL REFERENCES conversations (id),
  sender_id TEXT NOT NULL,
  client_message_id TEXT NOT NULL,
  sequence BIGINT NOT NULL CHECK (sequence >= 1),
  body TEXT NOT NULL CHECK (char_length(body) BETWEEN 1 AND 2000),
  created_at TIMESTAMPTZ NOT NULL,
  UNIQUE (conversation_id, sequence),
  UNIQUE (conversation_id, sender_id, client_message_id)
);

CREATE INDEX messages_history_idx ON messages (conversation_id, sequence DESC);

CREATE TABLE outbox (
  event_id UUID PRIMARY KEY,
  conversation_id UUID NOT NULL REFERENCES conversations (id),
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

CREATE TABLE delivery_projection (
  message_id UUID PRIMARY KEY REFERENCES messages (id),
  conversation_id UUID NOT NULL REFERENCES conversations (id),
  sequence BIGINT NOT NULL,
  delivered_at TIMESTAMPTZ NOT NULL
);
