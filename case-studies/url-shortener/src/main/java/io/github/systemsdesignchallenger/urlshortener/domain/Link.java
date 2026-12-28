package io.github.systemsdesignchallenger.urlshortener.domain;

import java.time.Instant;

public record Link(
    OwnerId owner,
    ShortCode code,
    DestinationUrl destination,
    LinkStatus status,
    long version,
    Instant createdAt,
    Instant updatedAt,
    Instant expiresAt) {

  public enum Outcome {
    FOUND,
    GONE
  }

  public Link {
    if (owner == null || code == null || destination == null || status == null
        || createdAt == null || updatedAt == null) {
      throw new UrlShortenerException(UrlShortenerException.Kind.INVALID_REQUEST, "Link fields are required");
    }
    if (version < 0) {
      throw new UrlShortenerException(UrlShortenerException.Kind.INVALID_REQUEST, "Version must be non-negative");
    }
  }

  public static Link create(
      OwnerId owner, ShortCode code, DestinationUrl destination, Instant now, Instant expiresAt) {
    requireFutureExpiry(expiresAt, now);
    return new Link(owner, code, destination, LinkStatus.ACTIVE, 0L, now, now, expiresAt);
  }

  public Outcome outcome(Instant now) {
    if (status == LinkStatus.RETIRED) {
      return Outcome.GONE;
    }
    if (expiresAt != null && !expiresAt.isAfter(now)) {
      return Outcome.GONE;
    }
    return Outcome.FOUND;
  }

  public Link update(DestinationUrl nextDestination, Instant nextExpiry, Instant now) {
    if (status != LinkStatus.ACTIVE) {
      throw new UrlShortenerException(UrlShortenerException.Kind.GONE, "Link is retired");
    }
    requireFutureExpiry(nextExpiry, now);
    return new Link(owner, code, nextDestination, status, version + 1, createdAt, now, nextExpiry);
  }

  public Link retire(Instant now) {
    if (status == LinkStatus.RETIRED) {
      return this;
    }
    return new Link(owner, code, destination, LinkStatus.RETIRED, version + 1, createdAt, now, expiresAt);
  }

  public boolean ownedBy(OwnerId candidate) {
    return owner.equals(candidate);
  }

  private static void requireFutureExpiry(Instant expiresAt, Instant now) {
    if (expiresAt != null && !expiresAt.isAfter(now)) {
      throw new UrlShortenerException(UrlShortenerException.Kind.INVALID_REQUEST, "Expiry must be in the future");
    }
  }
}
