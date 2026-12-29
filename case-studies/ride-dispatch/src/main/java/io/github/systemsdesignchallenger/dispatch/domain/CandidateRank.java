package io.github.systemsdesignchallenger.dispatch.domain;

import java.util.Comparator;

public record CandidateRank(String driverId, double distanceMeters) implements Comparable<CandidateRank> {
  private static final Comparator<CandidateRank> ORDER =
      Comparator.comparingDouble(CandidateRank::distanceMeters).thenComparing(CandidateRank::driverId);

  public CandidateRank {
    if (driverId == null || driverId.isBlank()) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Driver id is invalid");
    }
    if (!Double.isFinite(distanceMeters) || distanceMeters < 0) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Distance is invalid");
    }
  }

  @Override
  public int compareTo(CandidateRank other) {
    return ORDER.compare(this, other);
  }
}
