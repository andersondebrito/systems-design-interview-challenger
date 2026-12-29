package io.github.systemsdesignchallenger.dispatch.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  private static final Instant NOW = Instant.parse("2026-12-29T18:00:00Z");
  private static final Coordinate ORIGIN = new Coordinate(0.0, 0.0);

  @Test
  void coordinatesSequencesAndKeysAreValidated() {
    assertThrows(DispatchException.class, () -> new Coordinate(Double.NaN, 0));
    assertThrows(DispatchException.class, () -> new Coordinate(91, 0));
    assertThrows(DispatchException.class, () -> new Coordinate(0, 2));
    assertThrows(DispatchException.class, () -> ActorId.parse("Driver A"));
    assertThrows(DispatchException.class, () -> new LocationSequence(0));
    assertThrows(DispatchException.class, () -> IdempotencyKey.parse("short"));
    assertEquals("driver-a", ActorId.parse("driver-a").value());
    assertEquals(1L, new LocationSequence(1).value());
    assertEquals("ride-key-1", IdempotencyKey.parse("ride-key-1").value());
  }

  @Test
  void haversineAndRadiusToleranceAreDeterministic() {
    Coordinate near = northOf(ORIGIN, 1999.0);
    Coordinate boundary = northOf(ORIGIN, 2000.0);
    Coordinate outside = northOf(ORIGIN, 2001.0);
    assertEquals(0.0, DistanceMath.meters(ORIGIN, ORIGIN), 0.001);
    assertEquals(1999.0, DistanceMath.meters(ORIGIN, near), 0.5);
    assertTrue(DistanceMath.withinRadius(ORIGIN, near, 2000));
    assertTrue(DistanceMath.withinRadius(ORIGIN, boundary, 2000));
    assertFalse(DistanceMath.withinRadius(ORIGIN, outside, 2000));
    assertThrows(DispatchException.class, () -> DistanceMath.withinRadius(ORIGIN, near, 0));
  }

  @Test
  void staleAndDuplicateLocationsAreIgnored() {
    assertTrue(LocationFreshness.accept(1, NOW, null, null));
    assertFalse(LocationFreshness.accept(1, NOW, 1L, NOW));
    assertFalse(LocationFreshness.accept(1, NOW.plusSeconds(1), 2L, NOW));
    assertFalse(LocationFreshness.accept(3, NOW.minusSeconds(1), 2L, NOW));
    assertTrue(LocationFreshness.accept(3, NOW.plusSeconds(1), 2L, NOW));
    assertTrue(LocationFreshness.fresh(NOW, NOW.plusSeconds(30), Duration.ofSeconds(30)));
    assertFalse(LocationFreshness.fresh(NOW, NOW.plusSeconds(31), Duration.ofSeconds(30)));
    assertThrows(DispatchException.class, () -> LocationFreshness.accept(1, null, null, null));
  }

  @Test
  void rideTransitionsAndOfferLeaseAreFenced() {
    assertTrue(RideLifecycle.allowed(RideStatus.REQUESTED, RideStatus.OFFERED));
    assertTrue(RideLifecycle.allowed(RideStatus.OFFERED, RideStatus.ASSIGNED));
    assertTrue(RideLifecycle.allowed(RideStatus.OFFERED, RideStatus.REQUESTED));
    assertTrue(RideLifecycle.allowed(RideStatus.ASSIGNED, RideStatus.COMPLETED));
    assertFalse(RideLifecycle.allowed(RideStatus.COMPLETED, RideStatus.CANCELLED));
    assertFalse(RideLifecycle.allowed(RideStatus.REQUESTED, RideStatus.ASSIGNED));
    assertThrows(DispatchException.class, () -> RideLifecycle.require(RideStatus.ASSIGNED, RideStatus.OFFERED));
    OfferLease lease = new OfferLease(2, NOW.plusSeconds(15));
    assertTrue(lease.live(NOW));
    lease.requireLive(NOW, 2);
    assertThrows(DispatchException.class, () -> lease.requireLive(NOW.plusSeconds(15), 2));
    assertThrows(DispatchException.class, () -> lease.requireLive(NOW, 1));
    assertThrows(DispatchException.class, () -> new OfferLease(0, NOW));
  }

  @Test
  void candidatesRankByDistanceThenDriverId() {
    List<CandidateRank> ranked = new ArrayList<>();
    ranked.add(new CandidateRank("driver-b", 10));
    ranked.add(new CandidateRank("driver-a", 10));
    ranked.add(new CandidateRank("driver-c", 5));
    ranked.sort(CandidateRank::compareTo);
    assertEquals(List.of("driver-c", "driver-a", "driver-b"), ranked.stream().map(CandidateRank::driverId).toList());
    assertThrows(DispatchException.class, () -> new CandidateRank(" ", 1));
    assertThrows(DispatchException.class, () -> new CandidateRank("driver-a", -1));
    String first = RequestFingerprint.of("CREATE_RIDE\n0.0\n0.0");
    String second = RequestFingerprint.of("CREATE_RIDE\n0.0\n0.0");
    assertEquals(first, second);
    assertEquals(64, first.length());
  }

  private static Coordinate northOf(Coordinate origin, double meters) {
    double delta = Math.toDegrees(meters / DistanceMath.EARTH_RADIUS_METERS);
    return new Coordinate(origin.latitude() + delta, origin.longitude());
  }
}
