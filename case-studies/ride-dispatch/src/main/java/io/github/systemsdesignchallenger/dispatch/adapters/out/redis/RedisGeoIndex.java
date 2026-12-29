package io.github.systemsdesignchallenger.dispatch.adapters.out.redis;

import io.github.systemsdesignchallenger.dispatch.application.GeoIndex;
import io.github.systemsdesignchallenger.dispatch.domain.Coordinate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;

public final class RedisGeoIndex implements GeoIndex {
  static final String KEY = "dispatch:drivers";

  private final StringRedisTemplate redis;

  public RedisGeoIndex(StringRedisTemplate redis) {
    this.redis = redis;
  }

  @Override
  public boolean available() {
    try (var connection = redis.getConnectionFactory().getConnection()) {
      String pong = connection.ping();
      return pong != null;
    } catch (RuntimeException ex) {
      return false;
    }
  }

  @Override
  public void upsert(String driverId, Coordinate coordinate) {
    redis.opsForGeo().add(KEY, new Point(coordinate.longitude(), coordinate.latitude()), driverId);
  }

  @Override
  public void remove(String driverId) {
    redis.opsForZSet().remove(KEY, driverId);
  }

  @Override
  public List<Nearby> search(Coordinate pickup, double radiusMeters, int limit) {
    GeoResults<RedisGeoCommands.GeoLocation<String>> results = redis.opsForGeo().search(
        KEY,
        GeoReference.fromCoordinate(pickup.longitude(), pickup.latitude()),
        new Distance((radiusMeters + 50.0) / 1000.0, Metrics.KILOMETERS),
        RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs()
            .includeDistance()
            .sortAscending()
            .limit(limit));
    List<Nearby> nearby = new ArrayList<>();
    if (results == null) {
      return nearby;
    }
    results.forEach(result -> nearby.add(new Nearby(
        result.getContent().getName(),
        result.getDistance() == null ? 0.0 : result.getDistance().getValue() * 1000.0)));
    return nearby;
  }

  @Override
  public void clear() {
    redis.delete(KEY);
  }
}
