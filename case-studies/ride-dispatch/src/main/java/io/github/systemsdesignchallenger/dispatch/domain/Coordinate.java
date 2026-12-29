package io.github.systemsdesignchallenger.dispatch.domain;

public record Coordinate(double latitude, double longitude) {
  public Coordinate {
    if (!Double.isFinite(latitude) || !Double.isFinite(longitude)) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Coordinate is invalid");
    }
    if (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Coordinate is out of bounds");
    }
    if (Math.abs(latitude) > 1.0 || Math.abs(longitude) > 1.0) {
      throw new DispatchException(
          DispatchException.Kind.INVALID_REQUEST, "Coordinate is outside the synthetic study region");
    }
  }
}
