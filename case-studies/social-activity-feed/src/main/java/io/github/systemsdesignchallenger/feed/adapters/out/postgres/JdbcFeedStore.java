package io.github.systemsdesignchallenger.feed.adapters.out.postgres;

import io.github.systemsdesignchallenger.feed.application.FeedStore;
import io.github.systemsdesignchallenger.feed.domain.AccountVisibility;
import io.github.systemsdesignchallenger.feed.domain.FanoutMode;
import io.github.systemsdesignchallenger.feed.domain.FeedEvent;
import io.github.systemsdesignchallenger.feed.domain.PostVisibility;
import io.github.systemsdesignchallenger.feed.domain.RankedPost;
import io.github.systemsdesignchallenger.feed.domain.UserId;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcFeedStore implements FeedStore {
  private final JdbcClient jdbc;

  public JdbcFeedStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean accountExists(UserId userId) {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM accounts WHERE user_id = :id")
        .param("id", userId.value())
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public AccountVisibility accountVisibility(UserId userId) {
    return AccountVisibility.parse(jdbc.sql("SELECT visibility FROM accounts WHERE user_id = :id")
        .param("id", userId.value())
        .query(String.class)
        .single());
  }

  @Override
  public void setAccountVisibility(UserId userId, AccountVisibility visibility) {
    jdbc.sql("UPDATE accounts SET visibility = :visibility WHERE user_id = :id")
        .param("visibility", visibility.name())
        .param("id", userId.value())
        .update();
  }

  @Override
  public int followerCount(UserId userId) {
    Integer count = jdbc.sql("SELECT follower_count FROM accounts WHERE user_id = :id")
        .param("id", userId.value())
        .query(Integer.class)
        .single();
    return count == null ? 0 : count;
  }

  @Override
  public long feedVersion(UserId userId) {
    Long version = jdbc.sql("SELECT feed_version FROM accounts WHERE user_id = :id")
        .param("id", userId.value())
        .query(Long.class)
        .single();
    return version == null ? 0 : version;
  }

  @Override
  public void bumpFeedVersion(UserId userId) {
    jdbc.sql("UPDATE accounts SET feed_version = feed_version + 1 WHERE user_id = :id")
        .param("id", userId.value())
        .update();
  }

  @Override
  public boolean follow(UserId follower, UserId followee, Instant now) {
    int inserted = jdbc.sql("""
        INSERT INTO follows (follower_id, followee_id, created_at)
        VALUES (:follower, :followee, :created)
        ON CONFLICT DO NOTHING
        """)
        .param("follower", follower.value())
        .param("followee", followee.value())
        .param("created", ts(now))
        .update();
    if (inserted == 1) {
      jdbc.sql("UPDATE accounts SET follower_count = follower_count + 1 WHERE user_id = :id")
          .param("id", followee.value())
          .update();
    }
    return inserted == 1;
  }

  @Override
  public boolean unfollow(UserId follower, UserId followee) {
    int deleted = jdbc.sql("DELETE FROM follows WHERE follower_id = :follower AND followee_id = :followee")
        .param("follower", follower.value())
        .param("followee", followee.value())
        .update();
    if (deleted == 1) {
      jdbc.sql("""
          UPDATE accounts SET follower_count = GREATEST(follower_count - 1, 0) WHERE user_id = :id
          """)
          .param("id", followee.value())
          .update();
    }
    return deleted == 1;
  }

  @Override
  public boolean follows(UserId follower, UserId followee) {
    Integer count = jdbc.sql("""
        SELECT COUNT(*) FROM follows WHERE follower_id = :follower AND followee_id = :followee
        """)
        .param("follower", follower.value())
        .param("followee", followee.value())
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public void block(UserId blocker, UserId blocked, Instant now) {
    jdbc.sql("""
        INSERT INTO blocks (blocker_id, blocked_id, created_at)
        VALUES (:blocker, :blocked, :created)
        ON CONFLICT DO NOTHING
        """)
        .param("blocker", blocker.value())
        .param("blocked", blocked.value())
        .param("created", ts(now))
        .update();
  }

  @Override
  public void unblock(UserId blocker, UserId blocked) {
    jdbc.sql("DELETE FROM blocks WHERE blocker_id = :blocker AND blocked_id = :blocked")
        .param("blocker", blocker.value())
        .param("blocked", blocked.value())
        .update();
  }

  @Override
  public boolean blockedEitherWay(UserId left, UserId right) {
    Integer count = jdbc.sql("""
        SELECT COUNT(*) FROM blocks
        WHERE (blocker_id = :left AND blocked_id = :right)
           OR (blocker_id = :right AND blocked_id = :left)
        """)
        .param("left", left.value())
        .param("right", right.value())
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public Optional<StoredPost> findPostByIdempotency(UserId author, String key) {
    return jdbc.sql("SELECT * FROM posts WHERE author_id = :author AND idempotency_key = :key")
        .param("author", author.value())
        .param("key", key)
        .query(this::mapPost)
        .optional();
  }

  @Override
  public boolean insertPost(StoredPost post) {
    int inserted = jdbc.sql("""
        INSERT INTO posts (id, author_id, body, visibility, fanout_mode, created_at, idempotency_key)
        VALUES (:id, :author, :body, :visibility, :mode, :created, :key)
        ON CONFLICT (author_id, idempotency_key) DO NOTHING
        """)
        .param("id", post.id())
        .param("author", post.authorId().value())
        .param("body", post.body())
        .param("visibility", post.visibility().name())
        .param("mode", post.fanoutMode().name())
        .param("created", ts(post.createdAt()))
        .param("key", post.idempotencyKey())
        .update();
    return inserted == 1;
  }

  @Override
  public Optional<StoredPost> findPost(UUID id) {
    return jdbc.sql("SELECT * FROM posts WHERE id = :id").param("id", id).query(this::mapPost).optional();
  }

  @Override
  public void markDeleted(UUID id, Instant now) {
    jdbc.sql("UPDATE posts SET deleted_at = :now WHERE id = :id AND deleted_at IS NULL")
        .param("now", ts(now))
        .param("id", id)
        .update();
  }

  @Override
  public void insertOutbox(FeedEvent event, String payload) {
    jdbc.sql("""
        INSERT INTO outbox (event_id, author_id, partition_key, payload, created_at)
        VALUES (:id, :author, :key, :payload, :created)
        """)
        .param("id", event.eventId())
        .param("author", event.authorId())
        .param("key", event.authorId())
        .param("payload", payload)
        .param("created", ts(event.occurredAt()))
        .update();
  }

  @Override
  public List<OutboxRecord> claimUnpublished(int limit) {
    return jdbc.sql("""
        SELECT event_id, partition_key, payload FROM outbox
        WHERE published_at IS NULL
        ORDER BY created_at, event_id
        FOR UPDATE SKIP LOCKED
        LIMIT :limit
        """)
        .param("limit", limit)
        .query((rs, row) -> new OutboxRecord(
            rs.getObject("event_id", UUID.class), rs.getString("partition_key"), rs.getString("payload")))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant now) {
    jdbc.sql("UPDATE outbox SET published_at = :now WHERE event_id = :id")
        .param("now", ts(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean inboxContains(UUID eventId) {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM consumer_inbox WHERE event_id = :id")
        .param("id", eventId)
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public void insertInbox(UUID eventId, Instant now) {
    jdbc.sql("INSERT INTO consumer_inbox (event_id, processed_at) VALUES (:id, :now)")
        .param("id", eventId)
        .param("now", ts(now))
        .update();
  }

  @Override
  public void insertFanoutJob(UUID postId, UserId author, Instant now) {
    jdbc.sql("""
        INSERT INTO fanout_jobs (post_id, author_id, status, attempts, updated_at)
        VALUES (:post, :author, 'PENDING', 0, :now)
        ON CONFLICT DO NOTHING
        """)
        .param("post", postId)
        .param("author", author.value())
        .param("now", ts(now))
        .update();
  }

  @Override
  public Optional<FanoutJob> claimFanoutJob() {
    return jdbc.sql("""
        SELECT post_id, author_id, cursor_follower, attempts FROM fanout_jobs
        WHERE status = 'PENDING'
        ORDER BY updated_at, post_id
        FOR UPDATE SKIP LOCKED
        LIMIT 1
        """)
        .query((rs, row) -> new FanoutJob(
            rs.getObject("post_id", UUID.class),
            UserId.parse(rs.getString("author_id")),
            rs.getString("cursor_follower"),
            rs.getInt("attempts")))
        .optional()
        .map(job -> {
          jdbc.sql("UPDATE fanout_jobs SET attempts = attempts + 1 WHERE post_id = :id")
              .param("id", job.postId())
              .update();
          return job;
        });
  }

  @Override
  public List<UserId> followersAfter(UserId author, String cursor, int limit) {
    if (cursor == null || cursor.isBlank()) {
      return jdbc.sql("""
          SELECT follower_id FROM follows WHERE followee_id = :author
          ORDER BY follower_id LIMIT :limit
          """)
          .param("author", author.value())
          .param("limit", limit)
          .query(String.class)
          .list()
          .stream()
          .map(UserId::parse)
          .toList();
    }
    return jdbc.sql("""
        SELECT follower_id FROM follows
        WHERE followee_id = :author AND follower_id > :cursor
        ORDER BY follower_id LIMIT :limit
        """)
        .param("author", author.value())
        .param("cursor", cursor)
        .param("limit", limit)
        .query(String.class)
        .list()
        .stream()
        .map(UserId::parse)
        .toList();
  }

  @Override
  public void insertFeedInbox(UserId userId, StoredPost post) {
    jdbc.sql("""
        INSERT INTO feed_inbox (user_id, post_id, author_id, created_at)
        VALUES (:user, :post, :author, :created)
        ON CONFLICT DO NOTHING
        """)
        .param("user", userId.value())
        .param("post", post.id())
        .param("author", post.authorId().value())
        .param("created", ts(post.createdAt()))
        .update();
  }

  @Override
  public void updateFanoutJob(UUID postId, String cursor, String status, Instant now) {
    jdbc.sql("""
        UPDATE fanout_jobs SET cursor_follower = :cursor, status = :status, updated_at = :now
        WHERE post_id = :id
        """)
        .param("cursor", cursor)
        .param("status", status)
        .param("now", ts(now))
        .param("id", postId)
        .update();
  }

  @Override
  public List<RankedPost> inboxPage(UserId user, int limit) {
    return jdbc.sql("""
        SELECT post_id, author_id, created_at FROM feed_inbox
        WHERE user_id = :user
        ORDER BY created_at DESC, post_id DESC
        LIMIT :limit
        """)
        .param("user", user.value())
        .param("limit", limit)
        .query(this::mapRanked)
        .list();
  }

  @Override
  public List<RankedPost> pullPosts(UserId viewer, int limit) {
    return jdbc.sql("""
        SELECT p.id AS post_id, p.author_id, p.created_at
        FROM posts p
        JOIN follows f ON f.followee_id = p.author_id AND f.follower_id = :viewer
        WHERE p.fanout_mode = 'PULL' AND p.deleted_at IS NULL
        ORDER BY p.created_at DESC, p.id DESC
        LIMIT :limit
        """)
        .param("viewer", viewer.value())
        .param("limit", limit)
        .query(this::mapRanked)
        .list();
  }

  @Override
  public List<RankedPost> ownPosts(UserId author, int limit) {
    return jdbc.sql("""
        SELECT id AS post_id, author_id, created_at FROM posts
        WHERE author_id = :author AND deleted_at IS NULL
        ORDER BY created_at DESC, id DESC
        LIMIT :limit
        """)
        .param("author", author.value())
        .param("limit", limit)
        .query(this::mapRanked)
        .list();
  }

  @Override
  public int inboxCount(UUID postId) {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM feed_inbox WHERE post_id = :id")
        .param("id", postId)
        .query(Integer.class)
        .single();
    return count == null ? 0 : count;
  }

  @Override
  public int pendingFanoutJobs() {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM fanout_jobs WHERE status = 'PENDING'")
        .query(Integer.class)
        .single();
    return count == null ? 0 : count;
  }

  private StoredPost mapPost(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    Timestamp deleted = rs.getTimestamp("deleted_at");
    return new StoredPost(
        rs.getObject("id", UUID.class),
        UserId.parse(rs.getString("author_id")),
        rs.getString("body"),
        PostVisibility.parse(rs.getString("visibility")),
        FanoutMode.valueOf(rs.getString("fanout_mode")),
        rs.getTimestamp("created_at").toInstant(),
        deleted == null ? null : deleted.toInstant(),
        rs.getString("idempotency_key"));
  }

  private RankedPost mapRanked(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new RankedPost(
        rs.getObject("post_id", UUID.class),
        rs.getString("author_id"),
        rs.getTimestamp("created_at").toInstant());
  }

  private static Timestamp ts(Instant instant) {
    return Timestamp.from(instant);
  }
}
