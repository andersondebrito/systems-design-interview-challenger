package io.github.systemsdesignchallenger.video.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record PlaybackGrant(UUID assetId, Instant expiresAt) {
  public PlaybackGrant {
    if (assetId == null || expiresAt == null) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Playback grant is incomplete");
    }
  }

  public static PlaybackGrant issue(UUID assetId, Instant now, Duration ttl) {
    if (ttl == null || ttl.isZero() || ttl.isNegative() || ttl.compareTo(Duration.ofMinutes(15)) > 0) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Playback TTL is invalid");
    }
    return new PlaybackGrant(assetId, now.plus(ttl));
  }

  public boolean expired(Instant now) {
    return !now.isBefore(expiresAt);
  }

  public void requireAsset(UUID expected) {
    if (!assetId.equals(expected)) {
      throw new VideoException(VideoException.Kind.FORBIDDEN, "Playback grant is scoped to another asset");
    }
  }
}
