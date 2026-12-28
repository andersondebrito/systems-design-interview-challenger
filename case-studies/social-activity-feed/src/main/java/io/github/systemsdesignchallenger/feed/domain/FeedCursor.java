package io.github.systemsdesignchallenger.feed.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

public record FeedCursor(Instant createdAt, UUID postId) {
  public FeedCursor {
    if (createdAt == null || postId == null) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
  }

  public String encode() {
    String raw = createdAt.toEpochMilli() + ":" + postId;
    return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  public static FeedCursor parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      String decoded = new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.UTF_8);
      int split = decoded.indexOf(':');
      if (split < 1) {
        throw new IllegalArgumentException("missing separator");
      }
      Instant createdAt = Instant.ofEpochMilli(Long.parseLong(decoded.substring(0, split)));
      UUID postId = UUID.fromString(decoded.substring(split + 1));
      return new FeedCursor(createdAt, postId);
    } catch (RuntimeException ex) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
  }

  public boolean isBefore(Instant otherCreatedAt, UUID otherPostId) {
    int time = otherCreatedAt.compareTo(createdAt);
    if (time != 0) {
      return time < 0;
    }
    return otherPostId.toString().compareTo(postId.toString()) < 0;
  }
}
