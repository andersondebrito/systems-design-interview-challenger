package io.github.systemsdesignchallenger.dispatch.adapters.out.postgres;

import io.github.systemsdesignchallenger.dispatch.application.port.DispatchStore;
import io.github.systemsdesignchallenger.dispatch.domain.Coordinate;
import io.github.systemsdesignchallenger.dispatch.domain.RideStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcDispatchStore implements DispatchStore {
  private final JdbcClient jdbc;

  public JdbcDispatchStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean driverExists(String driverId) {
    return jdbc.sql("SELECT 1 FROM drivers WHERE id = :id")
        .param("id", driverId)
        .query(Integer.class)
        .optional()
        .isPresent();
  }

  @Override
  public Optional<DriverRow> findDriver(String driverId) {
    return jdbc.sql("""
            SELECT id, status, assigned_ride_id, offered_ride_id, offer_generation
            FROM drivers WHERE id = :id
            """)
        .param("id", driverId)
        .query(this::mapDriver)
        .optional();
  }

  @Override
  public Optional<DriverRow> lockDriver(String driverId) {
    return jdbc.sql("""
            SELECT id, status, assigned_ride_id, offered_ride_id, offer_generation
            FROM drivers WHERE id = :id FOR UPDATE
            """)
        .param("id", driverId)
        .query(this::mapDriver)
        .optional();
  }

  @Override
  public Optional<LocationRow> findLocation(String driverId) {
    return loadLocation(driverId, false);
  }

  @Override
  public Optional<LocationRow> lockLocation(String driverId) {
    return loadLocation(driverId, true);
  }

  @Override
  public void upsertLocation(LocationRow row) {
    jdbc.sql("""
            INSERT INTO driver_locations (driver_id, latitude, longitude, sequence, recorded_at, updated_at)
            VALUES (:id, :lat, :lon, :seq, :recorded, :updated)
            ON CONFLICT (driver_id) DO UPDATE
            SET latitude = EXCLUDED.latitude,
                longitude = EXCLUDED.longitude,
                sequence = EXCLUDED.sequence,
                recorded_at = EXCLUDED.recorded_at,
                updated_at = EXCLUDED.updated_at
            """)
        .param("id", row.driverId())
        .param("lat", row.coordinate().latitude())
        .param("lon", row.coordinate().longitude())
        .param("seq", row.sequence())
        .param("recorded", Timestamp.from(row.recordedAt()))
        .param("updated", Timestamp.from(row.updatedAt()))
        .update();
  }

  @Override
  public void insertReceipt(String driverId, long sequence, boolean accepted, Instant now) {
    jdbc.sql("""
            INSERT INTO location_receipts (driver_id, sequence, accepted, created_at)
            VALUES (:id, :seq, :accepted, :now)
            ON CONFLICT (driver_id, sequence) DO NOTHING
            """)
        .param("id", driverId)
        .param("seq", sequence)
        .param("accepted", accepted)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public boolean receiptExists(String driverId, long sequence) {
    return jdbc.sql("SELECT 1 FROM location_receipts WHERE driver_id = :id AND sequence = :seq")
        .param("id", driverId)
        .param("seq", sequence)
        .query(Integer.class)
        .optional()
        .isPresent();
  }

  @Override
  public List<LocationRow> listFreshLocations(Instant cutoff, int limit) {
    return jdbc.sql("""
            SELECT driver_id, latitude, longitude, sequence, recorded_at, updated_at
            FROM driver_locations
            WHERE recorded_at >= :cutoff
            ORDER BY driver_id
            LIMIT :limit
            """)
        .param("cutoff", Timestamp.from(cutoff))
        .param("limit", limit)
        .query(this::mapLocation)
        .list();
  }

  @Override
  public void insertRide(RideRow ride) {
    jdbc.sql("""
            INSERT INTO rides
              (id, rider_id, status, pickup_lat, pickup_lon, offered_driver_id, assigned_driver_id,
               offer_generation, offer_expires_at, request_expires_at, version, created_at, updated_at)
            VALUES
              (:id, :rider, :status, :lat, :lon, :offered, :assigned, :generation, :offerExp, :requestExp,
               :version, :created, :updated)
            """)
        .param("id", ride.id())
        .param("rider", ride.riderId())
        .param("status", ride.status().name())
        .param("lat", ride.pickup().latitude())
        .param("lon", ride.pickup().longitude())
        .param("offered", ride.offeredDriverId())
        .param("assigned", ride.assignedDriverId())
        .param("generation", ride.offerGeneration())
        .param("offerExp", timestamp(ride.offerExpiresAt()))
        .param("requestExp", Timestamp.from(ride.requestExpiresAt()))
        .param("version", ride.version())
        .param("created", Timestamp.from(ride.createdAt()))
        .param("updated", Timestamp.from(ride.updatedAt()))
        .update();
  }

  @Override
  public Optional<RideRow> findRide(UUID id) {
    return loadRide(id, false);
  }

  @Override
  public Optional<RideRow> lockRide(UUID id) {
    return loadRide(id, true);
  }

  @Override
  public boolean updateRide(RideRow ride, RideStatus expected, long expectedVersion) {
    int updated = jdbc.sql("""
            UPDATE rides
            SET status = :status,
                offered_driver_id = :offered,
                assigned_driver_id = :assigned,
                offer_generation = :generation,
                offer_expires_at = :offerExp,
                version = :version,
                updated_at = :updated
            WHERE id = :id AND status = :expected AND version = :expectedVersion
            """)
        .param("status", ride.status().name())
        .param("offered", ride.offeredDriverId())
        .param("assigned", ride.assignedDriverId())
        .param("generation", ride.offerGeneration())
        .param("offerExp", timestamp(ride.offerExpiresAt()))
        .param("version", ride.version())
        .param("updated", Timestamp.from(ride.updatedAt()))
        .param("id", ride.id())
        .param("expected", expected.name())
        .param("expectedVersion", expectedVersion)
        .update();
    return updated == 1;
  }

  @Override
  public void updateDriver(DriverRow driver) {
    jdbc.sql("""
            UPDATE drivers
            SET status = :status,
                assigned_ride_id = :assigned,
                offered_ride_id = :offered,
                offer_generation = :generation
            WHERE id = :id
            """)
        .param("status", driver.status())
        .param("assigned", driver.assignedRideId())
        .param("offered", driver.offeredRideId())
        .param("generation", driver.offerGeneration())
        .param("id", driver.id())
        .update();
  }

  @Override
  public List<RideRow> findExpiredOffers(Instant now, int limit) {
    return jdbc.sql("""
            SELECT id, rider_id, status, pickup_lat, pickup_lon, offered_driver_id, assigned_driver_id,
                   offer_generation, offer_expires_at, request_expires_at, version, created_at, updated_at
            FROM rides
            WHERE status = 'OFFERED' AND offer_expires_at <= :now
            ORDER BY offer_expires_at, id
            LIMIT :limit
            """)
        .param("now", Timestamp.from(now))
        .param("limit", limit)
        .query(this::mapRide)
        .list();
  }

  @Override
  public List<RideRow> findExpiredRequests(Instant now, int limit) {
    return jdbc.sql("""
            SELECT id, rider_id, status, pickup_lat, pickup_lon, offered_driver_id, assigned_driver_id,
                   offer_generation, offer_expires_at, request_expires_at, version, created_at, updated_at
            FROM rides
            WHERE status IN ('REQUESTED', 'OFFERED') AND request_expires_at <= :now
            ORDER BY request_expires_at, id
            LIMIT :limit
            """)
        .param("now", Timestamp.from(now))
        .param("limit", limit)
        .query(this::mapRide)
        .list();
  }

  @Override
  public Optional<RideRow> findOfferForDriver(String driverId) {
    return jdbc.sql("""
            SELECT id, rider_id, status, pickup_lat, pickup_lon, offered_driver_id, assigned_driver_id,
                   offer_generation, offer_expires_at, request_expires_at, version, created_at, updated_at
            FROM rides
            WHERE status = 'OFFERED' AND offered_driver_id = :driver
            """)
        .param("driver", driverId)
        .query(this::mapRide)
        .optional();
  }

  @Override
  public Optional<StoredResponse> findIdempotency(String actorId, String action, String key) {
    return jdbc.sql("""
            SELECT request_hash, response_status, response_body
            FROM idempotency_records
            WHERE actor_id = :actor AND action = :action AND idempotency_key = :key
            """)
        .param("actor", actorId)
        .param("action", action)
        .param("key", key)
        .query((rs, row) -> new StoredResponse(
            rs.getString("request_hash"), rs.getInt("response_status"), rs.getString("response_body")))
        .optional();
  }

  @Override
  public void saveIdempotency(String actorId, String action, String key, StoredResponse response, Instant now) {
    jdbc.sql("""
            INSERT INTO idempotency_records
              (actor_id, action, idempotency_key, request_hash, response_status, response_body, created_at)
            VALUES
              (:actor, :action, :key, :hash, :status, :body, :now)
            """)
        .param("actor", actorId)
        .param("action", action)
        .param("key", key)
        .param("hash", response.requestHash())
        .param("status", response.status())
        .param("body", response.body())
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public int rideCount() {
    return jdbc.sql("SELECT count(*) FROM rides").query(Integer.class).single();
  }

  @Override
  public int availableDriverCount() {
    return jdbc.sql("SELECT count(*) FROM drivers WHERE status = 'AVAILABLE'").query(Integer.class).single();
  }

  @Override
  public int deleteTerminalBefore(Instant cutoff, int limit) {
    List<UUID> ids = jdbc.sql("""
            SELECT id FROM rides
            WHERE status IN ('COMPLETED', 'CANCELLED', 'EXPIRED') AND updated_at < :cutoff
            ORDER BY updated_at, id
            LIMIT :limit
            """)
        .param("cutoff", Timestamp.from(cutoff))
        .param("limit", limit)
        .query(UUID.class)
        .list();
    int deleted = 0;
    for (UUID id : ids) {
      deleted += jdbc.sql("DELETE FROM rides WHERE id = :id").param("id", id).update();
    }
    return deleted;
  }

  private Optional<LocationRow> loadLocation(String driverId, boolean lock) {
    String sql = """
        SELECT driver_id, latitude, longitude, sequence, recorded_at, updated_at
        FROM driver_locations WHERE driver_id = :id
        """ + (lock ? " FOR UPDATE" : "");
    return jdbc.sql(sql).param("id", driverId).query(this::mapLocation).optional();
  }

  private Optional<RideRow> loadRide(UUID id, boolean lock) {
    String sql = """
        SELECT id, rider_id, status, pickup_lat, pickup_lon, offered_driver_id, assigned_driver_id,
               offer_generation, offer_expires_at, request_expires_at, version, created_at, updated_at
        FROM rides WHERE id = :id
        """ + (lock ? " FOR UPDATE" : "");
    return jdbc.sql(sql).param("id", id).query(this::mapRide).optional();
  }

  private DriverRow mapDriver(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new DriverRow(
        rs.getString("id"),
        rs.getString("status"),
        rs.getObject("assigned_ride_id", UUID.class),
        rs.getObject("offered_ride_id", UUID.class),
        rs.getLong("offer_generation"));
  }

  private LocationRow mapLocation(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new LocationRow(
        rs.getString("driver_id"),
        new Coordinate(rs.getDouble("latitude"), rs.getDouble("longitude")),
        rs.getLong("sequence"),
        rs.getTimestamp("recorded_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }

  private RideRow mapRide(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    Timestamp offerExp = rs.getTimestamp("offer_expires_at");
    return new RideRow(
        rs.getObject("id", UUID.class),
        rs.getString("rider_id"),
        RideStatus.valueOf(rs.getString("status")),
        new Coordinate(rs.getDouble("pickup_lat"), rs.getDouble("pickup_lon")),
        rs.getString("offered_driver_id"),
        rs.getString("assigned_driver_id"),
        rs.getLong("offer_generation"),
        offerExp == null ? null : offerExp.toInstant(),
        rs.getTimestamp("request_expires_at").toInstant(),
        rs.getLong("version"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }

  private static Timestamp timestamp(Instant instant) {
    return instant == null ? null : Timestamp.from(instant);
  }
}
