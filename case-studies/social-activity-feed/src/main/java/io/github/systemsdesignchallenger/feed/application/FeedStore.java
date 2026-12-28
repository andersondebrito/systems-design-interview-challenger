package io.github.systemsdesignchallenger.feed.application;

import io.github.systemsdesignchallenger.feed.domain.AccountVisibility;
import io.github.systemsdesignchallenger.feed.domain.FanoutMode;
import io.github.systemsdesignchallenger.feed.domain.FeedEvent;
import io.github.systemsdesignchallenger.feed.domain.PostVisibility;
import io.github.systemsdesignchallenger.feed.domain.RankedPost;
import io.github.systemsdesignchallenger.feed.domain.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeedStore {
  boolean accountExists(UserId userId);

  AccountVisibility accountVisibility(UserId userId);

  void setAccountVisibility(UserId userId, AccountVisibility visibility);

  int followerCount(UserId userId);

  long feedVersion(UserId userId);

  void bumpFeedVersion(UserId userId);

  boolean follow(UserId follower, UserId followee, Instant now);

  boolean unfollow(UserId follower, UserId followee);

  boolean follows(UserId follower, UserId followee);

  void block(UserId blocker, UserId blocked, Instant now);

  void unblock(UserId blocker, UserId blocked);

  boolean blockedEitherWay(UserId left, UserId right);

  Optional<StoredPost> findPostByIdempotency(UserId author, String key);

  boolean insertPost(StoredPost post);

  Optional<StoredPost> findPost(UUID id);

  void markDeleted(UUID id, Instant now);

  void insertOutbox(FeedEvent event, String payload);

  List<OutboxRecord> claimUnpublished(int limit);

  void markPublished(UUID eventId, Instant now);

  boolean inboxContains(UUID eventId);

  void insertInbox(UUID eventId, Instant now);

  void insertFanoutJob(UUID postId, UserId author, Instant now);

  Optional<FanoutJob> claimFanoutJob();

  List<UserId> followersAfter(UserId author, String cursor, int limit);

  void insertFeedInbox(UserId userId, StoredPost post);

  void updateFanoutJob(UUID postId, String cursor, String status, Instant now);

  List<RankedPost> inboxPage(UserId user, int limit);

  List<RankedPost> pullPosts(UserId viewer, int limit);

  List<RankedPost> ownPosts(UserId author, int limit);

  int inboxCount(UUID postId);

  int pendingFanoutJobs();

  record StoredPost(
      UUID id,
      UserId authorId,
      String body,
      PostVisibility visibility,
      FanoutMode fanoutMode,
      Instant createdAt,
      Instant deletedAt,
      String idempotencyKey) {}

  record OutboxRecord(UUID eventId, String partitionKey, String payload) {}

  record FanoutJob(UUID postId, UserId authorId, String cursorFollower, int attempts) {}
}
