package io.github.systemsdesignchallenger.dispatch.domain;

import java.time.Instant;

public record OfferLease(long generation, Instant expiresAt) {
  public OfferLease {
    if (generation < 1) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Offer generation is invalid");
    }
    if (expiresAt == null) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Offer expiry is required");
    }
  }

  public boolean live(Instant now) {
    return now != null && now.isBefore(expiresAt);
  }

  public void requireLive(Instant now, long expectedGeneration) {
    if (generation != expectedGeneration || !live(now)) {
      throw new DispatchException(DispatchException.Kind.OFFER_EXPIRED, "Offer is expired or fenced");
    }
  }
}
