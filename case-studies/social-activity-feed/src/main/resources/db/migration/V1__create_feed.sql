CREATE TABLE accounts (
  user_id TEXT PRIMARY KEY,
  visibility TEXT NOT NULL CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
  follower_count INT NOT NULL DEFAULT 0 CHECK (follower_count >= 0),
  feed_version BIGINT NOT NULL DEFAULT 0 CHECK (feed_version >= 0)
);

CREATE TABLE follows (
  follower_id TEXT NOT NULL REFERENCES accounts (user_id),
  followee_id TEXT NOT NULL REFERENCES accounts (user_id),
  created_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (follower_id, followee_id),
  CHECK (follower_id <> followee_id)
);

CREATE INDEX follows_followee_idx ON follows (followee_id, follower_id);

CREATE TABLE blocks (
  blocker_id TEXT NOT NULL REFERENCES accounts (user_id),
  blocked_id TEXT NOT NULL REFERENCES accounts (user_id),
  created_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (blocker_id, blocked_id),
  CHECK (blocker_id <> blocked_id)
);

CREATE TABLE posts (
  id UUID PRIMARY KEY,
  author_id TEXT NOT NULL REFERENCES accounts (user_id),
  body TEXT NOT NULL CHECK (char_length(body) BETWEEN 1 AND 500),
  visibility TEXT NOT NULL CHECK (visibility IN ('PUBLIC', 'FOLLOWERS')),
  fanout_mode TEXT NOT NULL CHECK (fanout_mode IN ('PUSH', 'PULL')),
  deleted_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL,
  idempotency_key TEXT NOT NULL,
  UNIQUE (author_id, idempotency_key)
);

CREATE INDEX posts_author_created_idx ON posts (author_id, created_at DESC, id DESC);

CREATE TABLE feed_inbox (
  user_id TEXT NOT NULL REFERENCES accounts (user_id),
  post_id UUID NOT NULL REFERENCES posts (id),
  author_id TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (user_id, post_id)
);

CREATE INDEX feed_inbox_user_order_idx ON feed_inbox (user_id, created_at DESC, post_id DESC);

CREATE TABLE fanout_jobs (
  post_id UUID PRIMARY KEY REFERENCES posts (id),
  author_id TEXT NOT NULL,
  cursor_follower TEXT,
  status TEXT NOT NULL CHECK (status IN ('PENDING', 'DONE')),
  attempts INT NOT NULL DEFAULT 0 CHECK (attempts >= 0),
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX fanout_jobs_pending_idx ON fanout_jobs (updated_at) WHERE status = 'PENDING';

CREATE TABLE outbox (
  event_id UUID PRIMARY KEY,
  author_id TEXT NOT NULL,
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

INSERT INTO accounts (user_id, visibility) VALUES
  ('client-a', 'PUBLIC'),
  ('client-b', 'PUBLIC'),
  ('client-c', 'PUBLIC'),
  ('client-d', 'PUBLIC'),
  ('celebrity', 'PUBLIC');
