package io.github.systemsdesignchallenger.dispatch.application;

import java.time.Instant;
import java.util.UUID;

public final class DispatchView {
  private DispatchView() {}

  public record LocationView(boolean accepted, String reason, long sequence) {}

  public record RideView(
      UUID id,
      String status,
      String riderId,
      String offeredDriverId,
      String assignedDriverId,
      long offerGeneration,
      Instant offerExpiresAt,
      Instant requestExpiresAt,
      long version,
      Instant createdAt) {}

  public record OfferView(UUID rideId, long offerGeneration, Instant offerExpiresAt) {}

  public record Diagnostics(int rides, int availableDrivers, boolean redisAvailable) {}

  public record RebuildResult(int indexedDrivers) {}

  public record CleanupResult(int expiredOffers, int expiredRequests) {}
}
