package io.github.systemsdesignchallenger.feed.domain;

import java.time.Instant;
import java.util.UUID;

public record FeedEvent(
    UUID eventId,
    String eventType,
    int eventVersion,
    Instant occurredAt,
    String correlationId,
    UUID postId,
    String authorId,
    String fanoutMode) {

  public static final int VERSION = 1;
  public static final String CREATED = "post.created";
  public static final String DELETED = "post.deleted";

  public static FeedEvent created(
      Instant now, String correlationId, UUID postId, String authorId, FanoutMode mode) {
    return new FeedEvent(
        UUID.randomUUID(), CREATED, VERSION, now, correlationId, postId, authorId, mode.name());
  }

  public static FeedEvent deleted(Instant now, String correlationId, UUID postId, String authorId) {
    return new FeedEvent(
        UUID.randomUUID(), DELETED, VERSION, now, correlationId, postId, authorId, FanoutMode.PUSH.name());
  }
}
