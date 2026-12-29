package io.github.systemsdesignchallenger.dispatch.application.port;

import io.github.systemsdesignchallenger.dispatch.domain.Coordinate;
import io.github.systemsdesignchallenger.dispatch.domain.RideStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DispatchStore {
  record DriverRow(String id, String status, UUID assignedRideId, UUID offeredRideId, long offerGeneration) {}

  record LocationRow(String driverId, Coordinate coordinate, long sequence, Instant recordedAt, Instant updatedAt) {}

  record RideRow(
      UUID id,
      String riderId,
      RideStatus status,
      Coordinate pickup,
      String offeredDriverId,
      String assignedDriverId,
      long offerGeneration,
      Instant offerExpiresAt,
      Instant requestExpiresAt,
      long version,
      Instant createdAt,
      Instant updatedAt) {}

  record StoredResponse(String requestHash, int status, String body) {}

  boolean driverExists(String driverId);

  Optional<DriverRow> findDriver(String driverId);

  Optional<DriverRow> lockDriver(String driverId);

  Optional<LocationRow> findLocation(String driverId);

  Optional<LocationRow> lockLocation(String driverId);

  void upsertLocation(LocationRow row);

  void insertReceipt(String driverId, long sequence, boolean accepted, Instant now);

  boolean receiptExists(String driverId, long sequence);

  List<LocationRow> listFreshLocations(Instant cutoff, int limit);

  void insertRide(RideRow ride);

  Optional<RideRow> findRide(UUID id);

  Optional<RideRow> lockRide(UUID id);

  boolean updateRide(RideRow ride, RideStatus expected, long expectedVersion);

  void updateDriver(DriverRow driver);

  List<RideRow> findExpiredOffers(Instant now, int limit);

  List<RideRow> findExpiredRequests(Instant now, int limit);

  Optional<RideRow> findOfferForDriver(String driverId);

  Optional<StoredResponse> findIdempotency(String actorId, String action, String key);

  void saveIdempotency(String actorId, String action, String key, StoredResponse response, Instant now);

  int rideCount();

  int availableDriverCount();

  int deleteTerminalBefore(Instant cutoff, int limit);
}
