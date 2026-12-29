package io.github.systemsdesignchallenger.dispatch.domain;

public final class DistanceMath {
  public static final double EARTH_RADIUS_METERS = 6_371_000.0;
  public static final double BOUNDARY_TOLERANCE_METERS = 0.5;

  private DistanceMath() {}

  public static double meters(Coordinate from, Coordinate to) {
    double lat1 = Math.toRadians(from.latitude());
    double lat2 = Math.toRadians(to.latitude());
    double dLat = lat2 - lat1;
    double dLon = Math.toRadians(to.longitude() - from.longitude());
    double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
        + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
    double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return EARTH_RADIUS_METERS * c;
  }

  public static boolean withinRadius(Coordinate from, Coordinate to, double radiusMeters) {
    if (radiusMeters <= 0) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Radius is invalid");
    }
    return meters(from, to) <= radiusMeters + BOUNDARY_TOLERANCE_METERS;
  }
}
