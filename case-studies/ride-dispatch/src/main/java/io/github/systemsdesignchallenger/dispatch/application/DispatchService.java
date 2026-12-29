package io.github.systemsdesignchallenger.dispatch.application;

import io.github.systemsdesignchallenger.dispatch.application.port.DispatchStore;
import io.github.systemsdesignchallenger.dispatch.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.dispatch.domain.ActorId;
import io.github.systemsdesignchallenger.dispatch.domain.CandidateRank;
import io.github.systemsdesignchallenger.dispatch.domain.Coordinate;
import io.github.systemsdesignchallenger.dispatch.domain.DispatchException;
import io.github.systemsdesignchallenger.dispatch.domain.DistanceMath;
import io.github.systemsdesignchallenger.dispatch.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.dispatch.domain.LocationFreshness;
import io.github.systemsdesignchallenger.dispatch.domain.LocationSequence;
import io.github.systemsdesignchallenger.dispatch.domain.OfferLease;
import io.github.systemsdesignchallenger.dispatch.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.dispatch.domain.RideLifecycle;
import io.github.systemsdesignchallenger.dispatch.domain.RideStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.ObjectMapper;

public final class DispatchService {
  private final DispatchStore store;
  private final GeoIndex geoIndex;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final DispatchMetrics metrics;
  private final SearchBulkhead bulkhead;
  private final double radiusMeters;
  private final Duration locationTtl;
  private final Duration offerTtl;
  private final Duration requestTtl;
  private final int searchLimit;
  private final int sqlFallbackLimit;

  public DispatchService(
      DispatchStore store,
      GeoIndex geoIndex,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      DispatchMetrics metrics,
      SearchBulkhead bulkhead,
      double radiusMeters,
      Duration locationTtl,
      Duration offerTtl,
      Duration requestTtl,
      int searchLimit,
      int sqlFallbackLimit) {
    this.store = store;
    this.geoIndex = geoIndex;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.bulkhead = bulkhead;
    this.radiusMeters = radiusMeters;
    this.locationTtl = locationTtl;
    this.offerTtl = offerTtl;
    this.requestTtl = requestTtl;
    this.searchLimit = searchLimit;
    this.sqlFallbackLimit = sqlFallbackLimit;
  }

  public DispatchView.LocationView updateLocation(
      ActorId driver, double latitude, double longitude, long sequence, Instant recordedAt) {
    Coordinate coordinate = new Coordinate(latitude, longitude);
    LocationSequence seq = new LocationSequence(sequence);
    Instant now = clock.instant();
    if (recordedAt == null || recordedAt.isAfter(now.plusSeconds(5))) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "recordedAt is invalid");
    }
    DispatchView.LocationView view = unitOfWork.call(() -> {
      if (!store.driverExists(driver.value())) {
        throw new DispatchException(DispatchException.Kind.FORBIDDEN, "Driver is not registered");
      }
      store.lockDriver(driver.value());
      var stored = store.lockLocation(driver.value());
      Long storedSeq = stored.map(DispatchStore.LocationRow::sequence).orElse(null);
      Instant storedAt = stored.map(DispatchStore.LocationRow::recordedAt).orElse(null);
      boolean accepted = LocationFreshness.accept(seq.value(), recordedAt, storedSeq, storedAt);
      store.insertReceipt(driver.value(), seq.value(), accepted, now);
      if (!accepted) {
        metrics.record("location", "stale");
        return new DispatchView.LocationView(false, storedSeq != null && seq.value() == storedSeq ? "DUPLICATE" : "STALE", seq.value());
      }
      store.upsertLocation(new DispatchStore.LocationRow(driver.value(), coordinate, seq.value(), recordedAt, now));
      metrics.record("location", "accepted");
      return new DispatchView.LocationView(true, "ACCEPTED", seq.value());
    });
    if (view.accepted()) {
      unitOfWork.call(() -> {
        indexIfAvailable(driver.value());
        return null;
      });
    }
    return view;
  }

  public IdempotentResponse createRide(ActorId rider, IdempotencyKey key, double latitude, double longitude) {
    Coordinate pickup = new Coordinate(latitude, longitude);
    String fingerprint = RequestFingerprint.of("CREATE_RIDE\n" + pickup.latitude() + "\n" + pickup.longitude());
    IdempotentResponse created = unitOfWork.call(() -> {
      IdempotentResponse replay = replay(rider.value(), "CREATE_RIDE", key.value(), fingerprint);
      if (replay != null) {
        metrics.record("create_ride", "replay");
        return replay;
      }
      Instant now = clock.instant();
      DispatchStore.RideRow ride = new DispatchStore.RideRow(
          UUID.randomUUID(),
          rider.value(),
          RideStatus.REQUESTED,
          pickup,
          null,
          null,
          0,
          null,
          now.plus(requestTtl),
          1,
          now,
          now);
      store.insertRide(ride);
      DispatchStore.RideRow offered = offerNearest(ride, now);
      String body = write(toView(offered));
      store.saveIdempotency(
          rider.value(), "CREATE_RIDE", key.value(), new DispatchStore.StoredResponse(fingerprint, 201, body), now);
      metrics.record("create_ride", offered.status() == RideStatus.OFFERED ? "offered" : "requested");
      return new IdempotentResponse(201, body);
    });
    return created;
  }

  public DispatchView.RideView getRide(ActorId actor, boolean driver, boolean operator, UUID rideId) {
    DispatchStore.RideRow ride = store.findRide(rideId)
        .orElseThrow(() -> new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found"));
    if (operator) {
      return toView(ride);
    }
    if (driver) {
      if (actor.value().equals(ride.offeredDriverId()) || actor.value().equals(ride.assignedDriverId())) {
        return toView(ride);
      }
      throw new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found");
    }
    if (!actor.value().equals(ride.riderId())) {
      throw new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found");
    }
    return toView(ride);
  }

  public DispatchView.OfferView currentOffer(ActorId driver) {
    Instant now = clock.instant();
    return store.findOfferForDriver(driver.value())
        .filter(ride -> ride.offerExpiresAt() != null && now.isBefore(ride.offerExpiresAt()))
        .map(ride -> new DispatchView.OfferView(ride.id(), ride.offerGeneration(), ride.offerExpiresAt()))
        .orElseThrow(() -> new DispatchException(DispatchException.Kind.NOT_FOUND, "Offer was not found"));
  }

  public IdempotentResponse accept(ActorId driver, IdempotencyKey key, UUID rideId) {
    String fingerprint = RequestFingerprint.of("ACCEPT\n" + rideId);
    return unitOfWork.call(() -> {
      IdempotentResponse replay = replay(driver.value(), "ACCEPT", key.value(), fingerprint);
      if (replay != null) {
        metrics.record("accept", "replay");
        return replay;
      }
      Instant now = clock.instant();
      DispatchStore.RideRow ride = store.lockRide(rideId)
          .orElseThrow(() -> new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found"));
      if (!driver.value().equals(ride.offeredDriverId())) {
        throw new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found");
      }
      RideLifecycle.require(ride.status(), RideStatus.ASSIGNED);
      new OfferLease(ride.offerGeneration(), ride.offerExpiresAt()).requireLive(now, ride.offerGeneration());
      DispatchStore.DriverRow driverRow = store.lockDriver(driver.value())
          .orElseThrow(() -> new DispatchException(DispatchException.Kind.FORBIDDEN, "Driver is not registered"));
      if (!"OFFERED".equals(driverRow.status()) || !rideId.equals(driverRow.offeredRideId())) {
        throw new DispatchException(DispatchException.Kind.CONFLICT, "Driver is not holding this offer");
      }
      DispatchStore.RideRow assigned = copy(
          ride, RideStatus.ASSIGNED, null, driver.value(), ride.offerGeneration(), null, ride.version() + 1, now);
      if (!store.updateRide(assigned, RideStatus.OFFERED, ride.version())) {
        throw new DispatchException(DispatchException.Kind.CONFLICT, "Ride assignment raced");
      }
      store.updateDriver(new DispatchStore.DriverRow(
          driver.value(), "ASSIGNED", rideId, null, driverRow.offerGeneration()));
      String body = write(toView(assigned));
      store.saveIdempotency(
          driver.value(), "ACCEPT", key.value(), new DispatchStore.StoredResponse(fingerprint, 200, body), now);
      metrics.record("accept", "assigned");
      return new IdempotentResponse(200, body);
    });
  }

  public DispatchView.RideView cancel(ActorId actor, boolean driver, UUID rideId) {
    record CancelOutcome(DispatchView.RideView view, String releasedDriverId) {}
    CancelOutcome outcome = unitOfWork.call(() -> {
      Instant now = clock.instant();
      DispatchStore.RideRow ride = store.lockRide(rideId)
          .orElseThrow(() -> new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found"));
      boolean owner = actor.value().equals(ride.riderId());
      boolean assignedDriver = driver && actor.value().equals(ride.assignedDriverId());
      boolean offeredDriver = driver && actor.value().equals(ride.offeredDriverId());
      if (!owner && !assignedDriver && !offeredDriver) {
        throw new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found");
      }
      RideLifecycle.require(ride.status(), RideStatus.CANCELLED);
      String released = ride.assignedDriverId() != null ? ride.assignedDriverId() : ride.offeredDriverId();
      releaseDriver(ride);
      DispatchStore.RideRow cancelled = copy(
          ride, RideStatus.CANCELLED, null, ride.assignedDriverId(), ride.offerGeneration(), null, ride.version() + 1, now);
      if (!store.updateRide(cancelled, ride.status(), ride.version())) {
        throw new DispatchException(DispatchException.Kind.CONFLICT, "Ride cancel raced");
      }
      metrics.record("cancel", "cancelled");
      return new CancelOutcome(toView(cancelled), released);
    });
    if (outcome.releasedDriverId() != null) {
      unitOfWork.call(() -> {
        indexIfAvailable(outcome.releasedDriverId());
        return null;
      });
    }
    return outcome.view();
  }

  public DispatchView.RideView complete(ActorId driver, UUID rideId) {
    DispatchView.RideView view = unitOfWork.call(() -> {
      Instant now = clock.instant();
      DispatchStore.RideRow ride = store.lockRide(rideId)
          .orElseThrow(() -> new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found"));
      if (!driver.value().equals(ride.assignedDriverId())) {
        throw new DispatchException(DispatchException.Kind.NOT_FOUND, "Ride was not found");
      }
      RideLifecycle.require(ride.status(), RideStatus.COMPLETED);
      store.lockDriver(driver.value()).ifPresent(row -> store.updateDriver(
          new DispatchStore.DriverRow(row.id(), "AVAILABLE", null, null, row.offerGeneration())));
      DispatchStore.RideRow completed = copy(
          ride, RideStatus.COMPLETED, null, ride.assignedDriverId(), ride.offerGeneration(), null, ride.version() + 1, now);
      if (!store.updateRide(completed, RideStatus.ASSIGNED, ride.version())) {
        throw new DispatchException(DispatchException.Kind.CONFLICT, "Ride complete raced");
      }
      metrics.record("complete", "completed");
      return toView(completed);
    });
    unitOfWork.call(() -> {
      indexIfAvailable(driver.value());
      return null;
    });
    return view;
  }

  public DispatchView.CleanupResult cleanup() {
    Instant now = clock.instant();
    int expiredOffers = 0;
    int expiredRequests = 0;
    for (DispatchStore.RideRow ride : store.findExpiredRequests(now, 50)) {
      if (expireRequest(ride.id(), now)) {
        expiredRequests++;
      }
    }
    for (DispatchStore.RideRow ride : store.findExpiredOffers(now, 50)) {
      if (expireOffer(ride.id(), now)) {
        expiredOffers++;
      }
    }
    store.deleteTerminalBefore(now.minus(Duration.ofDays(7)), 50);
    return new DispatchView.CleanupResult(expiredOffers, expiredRequests);
  }

  public DispatchView.RebuildResult rebuildIndex() {
    return unitOfWork.call(() -> {
      Instant cutoff = clock.instant().minus(locationTtl);
      List<DispatchStore.LocationRow> locations = store.listFreshLocations(cutoff, sqlFallbackLimit);
      try {
        geoIndex.clear();
        int indexed = 0;
        for (DispatchStore.LocationRow location : locations) {
          DispatchStore.DriverRow driver = store.findDriver(location.driverId()).orElse(null);
          if (driver != null && "AVAILABLE".equals(driver.status())
              && LocationFreshness.fresh(location.recordedAt(), clock.instant(), locationTtl)) {
            geoIndex.upsert(location.driverId(), location.coordinate());
            indexed++;
          }
        }
        metrics.record("rebuild", "ok");
        return new DispatchView.RebuildResult(indexed);
      } catch (RuntimeException ex) {
        throw new DispatchException(DispatchException.Kind.UNAVAILABLE, "Geo index rebuild failed");
      }
    });
  }

  public DispatchView.Diagnostics diagnostics() {
    return new DispatchView.Diagnostics(store.rideCount(), store.availableDriverCount(), geoIndex.available());
  }

  public void indexIfAvailable(String driverId) {
    var driver = store.lockDriver(driverId);
    var location = store.findLocation(driverId);
    if (driver.isEmpty() || location.isEmpty()) {
      return;
    }
    try {
      if ("AVAILABLE".equals(driver.get().status())
          && LocationFreshness.fresh(location.get().recordedAt(), clock.instant(), locationTtl)) {
        geoIndex.upsert(driverId, location.get().coordinate());
      } else {
        geoIndex.remove(driverId);
      }
    } catch (RuntimeException ignored) {
      metrics.record("index", "unavailable");
    }
  }

  private DispatchStore.RideRow offerNearest(DispatchStore.RideRow ride, Instant now) {
    List<CandidateRank> ranked = bulkhead.call(() -> rankCandidates(ride.pickup(), now));
    for (CandidateRank candidate : ranked) {
      try {
        DispatchStore.RideRow offered = tryOffer(ride, candidate.driverId(), now);
        if (offered != null) {
          return offered;
        }
      } catch (DataIntegrityViolationException ignored) {
        metrics.record("offer", "conflict");
      }
    }
    return ride;
  }

  private DispatchStore.RideRow tryOffer(DispatchStore.RideRow ride, String driverId, Instant now) {
    DispatchStore.DriverRow driver = store.lockDriver(driverId).orElse(null);
    if (driver == null || !"AVAILABLE".equals(driver.status())) {
      return null;
    }
    var location = store.findLocation(driverId);
    if (location.isEmpty() || !LocationFreshness.fresh(location.get().recordedAt(), now, locationTtl)) {
      return null;
    }
    if (!DistanceMath.withinRadius(ride.pickup(), location.get().coordinate(), radiusMeters)) {
      return null;
    }
    long generation = driver.offerGeneration() + 1;
    DispatchStore.RideRow offered = copy(
        ride, RideStatus.OFFERED, driverId, null, generation, now.plus(offerTtl), ride.version() + 1, now);
    RideLifecycle.require(ride.status(), RideStatus.OFFERED);
    if (!store.updateRide(offered, RideStatus.REQUESTED, ride.version())) {
      return null;
    }
    store.updateDriver(new DispatchStore.DriverRow(driverId, "OFFERED", null, ride.id(), generation));
    try {
      geoIndex.remove(driverId);
    } catch (RuntimeException ignored) {
      metrics.record("index", "unavailable");
    }
    metrics.record("offer", "created");
    return offered;
  }

  private List<CandidateRank> rankCandidates(Coordinate pickup, Instant now) {
    List<CandidateRank> ranked = new ArrayList<>();
    Instant cutoff = now.minus(locationTtl);
    boolean redisOk = false;
    try {
      if (geoIndex.available()) {
        for (GeoIndex.Nearby nearby : geoIndex.search(pickup, radiusMeters, searchLimit)) {
          var location = store.findLocation(nearby.driverId());
          var driver = store.lockDriver(nearby.driverId());
          if (location.isEmpty() || driver.isEmpty() || !"AVAILABLE".equals(driver.get().status())) {
            continue;
          }
          if (!LocationFreshness.fresh(location.get().recordedAt(), now, locationTtl)) {
            continue;
          }
          double meters = DistanceMath.meters(pickup, location.get().coordinate());
          if (DistanceMath.withinRadius(pickup, location.get().coordinate(), radiusMeters)) {
            ranked.add(new CandidateRank(nearby.driverId(), meters));
          }
        }
        redisOk = true;
        metrics.record("search", "redis");
      }
    } catch (RuntimeException ex) {
      metrics.record("search", "redis_unavailable");
    }
    if (!redisOk) {
      metrics.record("search", "sql_fallback");
      for (DispatchStore.LocationRow location : store.listFreshLocations(cutoff, sqlFallbackLimit)) {
        var driver = store.lockDriver(location.driverId());
        if (driver.isEmpty() || !"AVAILABLE".equals(driver.get().status())) {
          continue;
        }
        if (!LocationFreshness.fresh(location.recordedAt(), now, locationTtl)) {
          continue;
        }
        if (DistanceMath.withinRadius(pickup, location.coordinate(), radiusMeters)) {
          ranked.add(new CandidateRank(location.driverId(), DistanceMath.meters(pickup, location.coordinate())));
        }
      }
    }
    ranked.sort(CandidateRank::compareTo);
    return ranked;
  }

  private boolean expireOffer(UUID rideId, Instant now) {
    return Boolean.TRUE.equals(unitOfWork.call(() -> {
      DispatchStore.RideRow ride = store.lockRide(rideId).orElse(null);
      if (ride == null || ride.status() != RideStatus.OFFERED || ride.offerExpiresAt() == null
          || ride.offerExpiresAt().isAfter(now)) {
        return false;
      }
      if (!ride.requestExpiresAt().isAfter(now)) {
        return expireLocked(ride, now);
      }
      String released = ride.offeredDriverId();
      releaseDriver(ride);
      DispatchStore.RideRow requested = copy(
          ride, RideStatus.REQUESTED, null, null, ride.offerGeneration(), null, ride.version() + 1, now);
      if (!store.updateRide(requested, RideStatus.OFFERED, ride.version())) {
        return false;
      }
      if (released != null) {
        indexIfAvailable(released);
      }
      offerNearest(requested, now);
      metrics.record("offer", "expired");
      return true;
    }));
  }

  private boolean expireRequest(UUID rideId, Instant now) {
    return Boolean.TRUE.equals(unitOfWork.call(() -> {
      DispatchStore.RideRow ride = store.lockRide(rideId).orElse(null);
      if (ride == null || ride.status().terminal() || ride.requestExpiresAt().isAfter(now)) {
        return false;
      }
      return expireLocked(ride, now);
    }));
  }

  private boolean expireLocked(DispatchStore.RideRow ride, Instant now) {
    if (ride.status() != RideStatus.REQUESTED && ride.status() != RideStatus.OFFERED) {
      return false;
    }
    String released = ride.assignedDriverId() != null ? ride.assignedDriverId() : ride.offeredDriverId();
    releaseDriver(ride);
    DispatchStore.RideRow expired = copy(
        ride, RideStatus.EXPIRED, null, null, ride.offerGeneration(), null, ride.version() + 1, now);
    boolean updated = store.updateRide(expired, ride.status(), ride.version());
    if (updated) {
      if (released != null) {
        indexIfAvailable(released);
      }
      metrics.record("request", "expired");
    }
    return updated;
  }

  private void releaseDriver(DispatchStore.RideRow ride) {
    String driverId = ride.assignedDriverId() != null ? ride.assignedDriverId() : ride.offeredDriverId();
    if (driverId == null) {
      return;
    }
    store.lockDriver(driverId).ifPresent(row -> store.updateDriver(
        new DispatchStore.DriverRow(row.id(), "AVAILABLE", null, null, row.offerGeneration())));
  }

  private IdempotentResponse replay(String actor, String action, String key, String fingerprint) {
    return store.findIdempotency(actor, action, key)
        .map(stored -> {
          if (!stored.requestHash().equals(fingerprint)) {
            throw new DispatchException(
                DispatchException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different payload");
          }
          return new IdempotentResponse(stored.status(), stored.body());
        })
        .orElse(null);
  }

  private DispatchStore.RideRow copy(
      DispatchStore.RideRow ride,
      RideStatus status,
      String offered,
      String assigned,
      long generation,
      Instant offerExpires,
      long version,
      Instant now) {
    return new DispatchStore.RideRow(
        ride.id(),
        ride.riderId(),
        status,
        ride.pickup(),
        offered,
        assigned,
        generation,
        offerExpires,
        ride.requestExpiresAt(),
        version,
        ride.createdAt(),
        now);
  }

  private DispatchView.RideView toView(DispatchStore.RideRow ride) {
    return new DispatchView.RideView(
        ride.id(),
        ride.status().name(),
        ride.riderId(),
        ride.offeredDriverId(),
        ride.assignedDriverId(),
        ride.offerGeneration(),
        ride.offerExpiresAt(),
        ride.requestExpiresAt(),
        ride.version(),
        ride.createdAt());
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON write failed", ex);
    }
  }

}
