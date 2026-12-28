package io.github.systemsdesignchallenger.feed.domain;

import java.time.Instant;
import java.util.UUID;

public record RankedPost(UUID id, String authorId, Instant createdAt) implements Comparable<RankedPost> {
  @Override
  public int compareTo(RankedPost other) {
    int time = other.createdAt.compareTo(createdAt);
    if (time != 0) {
      return time;
    }
    return other.id.toString().compareTo(id.toString());
  }
}
