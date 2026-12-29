package io.github.systemsdesignchallenger.dispatch.application;

import io.github.systemsdesignchallenger.dispatch.domain.Coordinate;
import java.util.List;

public interface GeoIndex {
  record Nearby(String driverId, double distanceMeters) {}

  boolean available();

  void upsert(String driverId, Coordinate coordinate);

  void remove(String driverId);

  List<Nearby> search(Coordinate pickup, double radiusMeters, int limit);

  void clear();
}
