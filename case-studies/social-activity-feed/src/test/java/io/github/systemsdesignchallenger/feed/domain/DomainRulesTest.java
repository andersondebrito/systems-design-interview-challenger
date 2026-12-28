package io.github.systemsdesignchallenger.feed.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void rejectsInvalidIdentityTextAndCursor() {
    assertThrows(FeedException.class, () -> UserId.parse(""));
    assertThrows(FeedException.class, () -> new PostText(""));
    assertThrows(FeedException.class, () -> new PostText("x".repeat(501)));
    assertThrows(FeedException.class, () -> FeedCursor.parse("nope"));
    assertThrows(FeedException.class, () -> PageLimit.parse(0));
    assertThrows(FeedException.class, () -> IdempotencyKey.parse("short"));
    assertThrows(FeedException.class, () -> AccountVisibility.parse("SECRET"));
  }

  @Test
  void celebrityThresholdSelectsPullFanout() {
    assertEquals(FanoutMode.PUSH, FanoutPolicy.modeFor(2, 3));
    assertEquals(FanoutMode.PULL, FanoutPolicy.modeFor(3, 3));
    assertThrows(FeedException.class, () -> FanoutPolicy.modeFor(-1, 3));
  }

  @Test
  void mergeDedupsAndKeepsStableOrder() {
    Instant t1 = Instant.parse("2026-12-28T12:00:01Z");
    Instant t2 = Instant.parse("2026-12-28T12:00:02Z");
    UUID older = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    UUID newer = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    RankedPost first = new RankedPost(older, "client-a", t1);
    RankedPost second = new RankedPost(newer, "client-b", t2);
    List<RankedPost> merged = FeedMerger.merge(List.of(first, second), List.of(second), null, 10);
    assertEquals(List.of(second, first), merged);
    FeedCursor cursor = new FeedCursor(t2, newer);
    assertEquals(List.of(first), FeedMerger.merge(List.of(first, second), List.of(), cursor, 10));
    assertEquals(cursor, FeedCursor.parse(cursor.encode()));
  }

  @Test
  void visibilityHidesDeletedBlockedAndPrivatePosts() {
    UserId viewer = UserId.parse("client-a");
    UserId author = UserId.parse("client-b");
    assertTrue(VisibilityPolicy.canRead(
        viewer, author, AccountVisibility.PUBLIC, PostVisibility.PUBLIC, false, true, false));
    assertFalse(VisibilityPolicy.canRead(
        viewer, author, AccountVisibility.PUBLIC, PostVisibility.PUBLIC, true, true, false));
    assertFalse(VisibilityPolicy.canRead(
        viewer, author, AccountVisibility.PUBLIC, PostVisibility.PUBLIC, false, true, true));
    assertFalse(VisibilityPolicy.canRead(
        viewer, author, AccountVisibility.PRIVATE, PostVisibility.PUBLIC, false, false, false));
    assertFalse(VisibilityPolicy.canRead(
        viewer, author, AccountVisibility.PUBLIC, PostVisibility.FOLLOWERS, false, false, false));
    assertTrue(VisibilityPolicy.canRead(
        author, author, AccountVisibility.PRIVATE, PostVisibility.FOLLOWERS, false, false, false));
  }

  @Test
  void eventAndLimitCarryStudyBounds() {
    FeedEvent event = FeedEvent.created(
        Instant.parse("2026-12-28T12:00:00Z"),
        "corr-1",
        UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
        "client-a",
        FanoutMode.PUSH);
    assertEquals(FeedEvent.CREATED, event.eventType());
    assertEquals(1, event.eventVersion());
    assertEquals(20, PageLimit.parse(null).value());
    assertEquals(PostVisibility.PUBLIC, PostVisibility.parse(null));
    FeedEvent deleted = FeedEvent.deleted(
        event.occurredAt(), "corr-1", event.postId(), "client-a");
    assertEquals(FeedEvent.DELETED, deleted.eventType());
    assertEquals(FanoutMode.PULL, FanoutMode.valueOf("PULL"));
  }
}
